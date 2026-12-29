"""Navet Popup: popups with camera and answer buttons on Google TV."""
from __future__ import annotations

import asyncio
import hmac
import logging
import uuid
from datetime import timedelta

import voluptuous as vol

from homeassistant.components import webhook
from homeassistant.components.http.auth import async_sign_path
from homeassistant.config_entries import ConfigEntry
from homeassistant.const import Platform
from homeassistant.core import HomeAssistant, ServiceCall, SupportsResponse
from homeassistant.exceptions import HomeAssistantError, ServiceValidationError
from homeassistant.helpers import config_validation as cv, device_registry as dr
from homeassistant.helpers.aiohttp_client import async_get_clientsession
from homeassistant.helpers.dispatcher import async_dispatcher_send
from homeassistant.helpers.network import NoURLAvailableError, get_url

from .api import NavetClient, NavetError
from .const import DOMAIN, EVENT_ACTION
from .frontend import async_setup_frontend
from .templates import Templates, fill

_LOGGER = logging.getLogger(__name__)
PLATFORMS = [Platform.NOTIFY, Platform.SENSOR, Platform.SWITCH]
CONFIG_SCHEMA = cv.config_entry_only_config_schema(DOMAIN)

POSITIONS = [
    "top_left", "top_center", "top_right",
    "center_left", "center", "center_right",
    "bottom_left", "bottom_center", "bottom_right", "custom",
]
PERCENT = vol.All(vol.Coerce(int), vol.Range(min=0, max=100))

SHOW_SCHEMA = vol.Schema(
    {
        vol.Optional("device_id"): vol.All(cv.ensure_list, [str]),
        vol.Optional("template"): cv.string,
        vol.Optional("variables"): dict,
        vol.Optional("id"): cv.string,
        vol.Optional("title"): cv.string,
        vol.Optional("message"): cv.string,
        vol.Optional("icon"): cv.string,
        vol.Optional("duration"): vol.All(vol.Coerce(int), vol.Range(min=0, max=86400)),
        vol.Optional("position"): vol.In(POSITIONS),
        vol.Optional("x"): PERCENT,
        vol.Optional("y"): PERCENT,
        vol.Optional("margin"): PERCENT,
        vol.Optional("size"): vol.In(["small", "medium", "large", "fullscreen", "banner"]),
        vol.Optional("width_percent"): PERCENT,
        vol.Optional("style"): vol.In(["info", "success", "warning", "alarm"]),
        vol.Optional("color"): cv.string,
        vol.Optional("background"): cv.string,
        vol.Optional("opacity"): PERCENT,
        vol.Optional("text_color"): cv.string,
        vol.Optional("background_image"): cv.string,
        vol.Optional("image_dim"): PERCENT,
        vol.Optional("ok_button"): cv.boolean,
        vol.Optional("buttons"): vol.All(cv.ensure_list, [vol.Any(cv.string, dict)], vol.Length(max=6)),
        vol.Optional("actions"): vol.All(cv.ensure_list, [dict], vol.Length(max=6)),
        vol.Optional("default_button"): cv.string,
        vol.Optional("timeout_action"): cv.string,
        vol.Optional("countdown"): cv.boolean,
        vol.Optional("camera_entity"): cv.entity_id,
        vol.Optional("camera_mode"): vol.In(["live", "live_hls", "snapshot"]),
        vol.Optional("image_url"): cv.string,
        vol.Optional("image_refresh"): vol.All(vol.Coerce(int), vol.Range(min=0, max=3600)),
        vol.Optional("video_url"): cv.string,
        vol.Optional("video_type"): vol.In(["mjpeg", "hls", "rtsp", "mp4"]),
        vol.Optional("mute"): cv.boolean,
        vol.Optional("progress"): PERCENT,
        vol.Optional("sound"): vol.In(["none", "chime", "alarm"]),
        vol.Optional("tts"): cv.string,
        vol.Optional("wake"): cv.boolean,
        vol.Optional("priority"): vol.All(vol.Coerce(int), vol.Range(min=0, max=100)),
        vol.Optional("language"): vol.In(["auto", "en", "sv"]),
        vol.Optional("wait"): cv.boolean,
        vol.Optional("wait_timeout"): vol.All(vol.Coerce(int), vol.Range(min=1, max=3600)),
    }
)
DEFAULTS = {
    "title": "", "message": "", "duration": 15, "position": "top_right", "size": "medium",
    "style": "info", "ok_button": False, "camera_mode": "live", "wait": False, "wait_timeout": 120,
}
# What a template may hold: everything a popup can, but not which call it belongs to.
TEMPLATE_KEYS = {str(k) for k in SHOW_SCHEMA.schema} - {"template", "variables", "id"}
SAVE_SCHEMA = SHOW_SCHEMA.extend({vol.Required("name"): vol.All(cv.string, vol.Length(min=1, max=60))})
DELETE_SCHEMA = vol.Schema({vol.Required("name"): cv.string})

DISMISS_SCHEMA = vol.Schema(
    {vol.Optional("device_id"): vol.All(cv.ensure_list, [str]), vol.Optional("id", default=""): cv.string}
)


def _targets(hass: HomeAssistant, device_ids: list[str] | None) -> list[ConfigEntry]:
    """The TVs that a call is aimed at; all of them when none is given."""
    loaded = {e.entry_id: e for e in hass.config_entries.async_loaded_entries(DOMAIN)}
    if not device_ids:
        entries = list(loaded.values())
    else:
        registry = dr.async_get(hass)
        entries = []
        for device_id in device_ids:
            device = registry.async_get(device_id)
            found = [loaded[i] for i in (device.config_entries if device else []) if i in loaded]
            if not found:
                raise ServiceValidationError(f"Unknown Navet Popup TV: {device_id}")
            entries.extend(found)
    if not entries:
        raise ServiceValidationError("No Navet Popup TV is set up")
    return entries


def _ha_url(hass: HomeAssistant) -> str:
    try:
        return get_url(hass, allow_external=False, allow_ip=True)
    except NoURLAvailableError as err:
        raise HomeAssistantError(
            "Set the local network URL under Settings > System > Network"
        ) from err


async def _camera(hass: HomeAssistant, popup: dict, entity_id: str, mode: str) -> None:
    """Turn a camera entity into a URL that the TV can open without logging in."""
    if hass.states.get(entity_id) is None:
        raise ServiceValidationError(f"Unknown camera: {entity_id}")

    def signed(path: str) -> str:
        return _ha_url(hass) + async_sign_path(hass, path, timedelta(hours=12))

    if mode == "live_hls":
        from homeassistant.components.camera import async_request_stream

        popup["video_url"] = _ha_url(hass) + await async_request_stream(hass, entity_id, "hls")
        popup["video_type"] = "hls"
        # Not every TV can play HA's HLS; the app then switches to MJPEG.
        popup["fallback_url"] = signed(f"/api/camera_proxy_stream/{entity_id}")
    elif mode == "snapshot":
        popup["image_url"] = signed(f"/api/camera_proxy/{entity_id}")
    else:
        popup["video_url"] = signed(f"/api/camera_proxy_stream/{entity_id}")
        popup["video_type"] = "mjpeg"


async def async_setup(hass: HomeAssistant, config) -> bool:
    data = hass.data.setdefault(DOMAIN, {"clients": {}, "waiting": {}})
    templates = Templates(hass)
    await templates.load()
    await async_setup_frontend(hass, templates)

    async def save_template(call: ServiceCall) -> None:
        values = dict(call.data)
        name = values.pop("name")
        await templates.save(name, {k: v for k, v in values.items() if k in TEMPLATE_KEYS})

    async def delete_template(call: ServiceCall) -> None:
        if not await templates.delete(call.data["name"]):
            raise ServiceValidationError("Only your own templates can be deleted")

    async def show(call: ServiceCall):
        data_in = dict(call.data)
        template = data_in.pop("template", None)
        variables = data_in.pop("variables", {})
        base = {}
        if template:
            base = templates.get(template)
            if base is None:
                raise ServiceValidationError(f"Unknown template: {template}")
        popup = fill({**DEFAULTS, **base, **data_in}, variables)
        entries = _targets(hass, popup.pop("device_id", None))
        wait = popup.pop("wait")
        wait_timeout = popup.pop("wait_timeout")
        popup.setdefault("id", uuid.uuid4().hex)
        popup_id = popup["id"]
        camera = popup.pop("camera_entity", None)
        mode = popup.pop("camera_mode")
        if camera:
            await _camera(hass, popup, camera, mode)
        ok = popup.pop("ok_button")
        # A popup that never times out must have a way to be closed.
        if not popup.get("buttons") and not popup.get("actions") and (ok or popup["duration"] == 0):
            popup["buttons"] = [{"id": "ok", "label": "OK"}]

        answer: asyncio.Future = hass.loop.create_future()
        if wait:
            data["waiting"][popup_id] = answer
        try:
            sent, errors = [], []
            for entry in entries:
                body = dict(popup)
                body["callback_url"] = _ha_url(hass) + webhook.async_generate_path(
                    entry.data["webhook_id"]
                )
                try:
                    result = await data["clients"][entry.entry_id].notify(body)
                    if result.get("ok"):
                        sent.append(entry)
                    else:
                        errors.append(f"{entry.title}: {result.get('error')}")
                except NavetError as err:
                    errors.append(f"{entry.title}: {err}")
            if errors:
                _LOGGER.warning("Popup not shown: %s", "; ".join(errors))
            if not sent:
                raise HomeAssistantError("; ".join(errors))
            if not wait:
                return {"id": popup_id, "action": None} if call.return_response else None
            try:
                result = await asyncio.wait_for(answer, wait_timeout)
            except asyncio.TimeoutError:
                result = {"id": popup_id, "action": "no_answer", "tv": None}
            # The first answer wins: remove the popup from the other TVs.
            for entry in sent:
                if len(sent) > 1 and entry.title != result["tv"]:
                    try:
                        await data["clients"][entry.entry_id].dismiss(popup_id)
                    except NavetError:
                        pass
            return result if call.return_response else None
        finally:
            if data["waiting"].get(popup_id) is answer:
                del data["waiting"][popup_id]

    async def dismiss(call: ServiceCall) -> None:
        for entry in _targets(hass, call.data.get("device_id")):
            try:
                await data["clients"][entry.entry_id].dismiss(call.data["id"])
            except NavetError as err:
                raise HomeAssistantError(str(err)) from err

    hass.services.async_register(
        DOMAIN, "show", show, schema=SHOW_SCHEMA, supports_response=SupportsResponse.OPTIONAL
    )
    hass.services.async_register(DOMAIN, "dismiss", dismiss, schema=DISMISS_SCHEMA)
    hass.services.async_register(DOMAIN, "save_template", save_template, schema=SAVE_SCHEMA)
    hass.services.async_register(DOMAIN, "delete_template", delete_template, schema=DELETE_SCHEMA)
    return True


async def async_setup_entry(hass: HomeAssistant, entry: ConfigEntry) -> bool:
    data = hass.data[DOMAIN]
    if "webhook_id" not in entry.data:
        hass.config_entries.async_update_entry(
            entry, data={**entry.data, "webhook_id": webhook.async_generate_id()}
        )
    data["clients"][entry.entry_id] = NavetClient(
        async_get_clientsession(hass), entry.data["host"], entry.data["port"], entry.data["token"]
    )

    async def answered(hass: HomeAssistant, webhook_id, request):
        try:
            body = await request.json()
            popup_id, action = str(body["id"]), str(body["action"])
            token = str(body["token"])
        except (ValueError, KeyError, TypeError):
            return None
        if not hmac.compare_digest(token.encode(), entry.data["token"].encode()):
            _LOGGER.warning("Answer with wrong pairing code ignored")
            return None
        device = dr.async_get(hass).async_get_device(identifiers={(DOMAIN, entry.unique_id)})
        result = {"id": popup_id, "action": action, "tv": entry.title}
        hass.bus.async_fire(EVENT_ACTION, {**result, "device_id": device.id if device else None})
        async_dispatcher_send(hass, f"{DOMAIN}_{entry.entry_id}", result)
        waiting = data["waiting"].get(popup_id)
        # A timeout or "back" on one of several TVs must not beat a real answer.
        if waiting and not waiting.done() and (action != "timeout" or len(data["clients"]) == 1):
            waiting.set_result(result)
        return None

    webhook.async_register(
        hass, DOMAIN, f"Navet Popup {entry.title}", entry.data["webhook_id"], answered,
        local_only=True, allowed_methods=["POST"],
    )
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    return True


async def async_unload_entry(hass: HomeAssistant, entry: ConfigEntry) -> bool:
    if not await hass.config_entries.async_unload_platforms(entry, PLATFORMS):
        return False
    webhook.async_unregister(hass, entry.data["webhook_id"])
    hass.data[DOMAIN]["clients"].pop(entry.entry_id, None)
    return True
