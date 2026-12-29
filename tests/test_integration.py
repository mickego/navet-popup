"""End-to-end: Home Assistant -> the app's real HTTP server -> webhook answer -> HA."""
import asyncio
import json
import shutil
import subprocess
from pathlib import Path
from types import SimpleNamespace

import pytest
from homeassistant.components import webhook
from homeassistant.setup import async_setup_component
from pytest_homeassistant_custom_component.common import MockConfigEntry

ROOT = Path(__file__).parent.parent


@pytest.fixture
def tv(tmp_path, socket_enabled):
    subprocess.run(["javac", "-d", tmp_path, ROOT / "android/src/se/navet/popup/HttpServer.java",
                    ROOT / "tests/FakeTv.java"], check=True)
    proc = subprocess.Popen(["java", "-cp", tmp_path, "FakeTv", "17980"], stdout=subprocess.PIPE, text=True)
    while "ready" not in proc.stdout.readline():
        pass
    yield proc
    proc.kill()


def received(tv, path):
    while True:
        line = tv.stdout.readline()
        if line.startswith(path + " "):
            return json.loads(line[len(path) + 1:] or "{}")


async def test_flow(hass, tv, enable_custom_integrations, hass_client_no_auth):
    hass.config.internal_url = "http://192.168.1.2:8123"
    await async_setup_component(hass, "http", {})

    result = await hass.config_entries.flow.async_init("navet_popup", context={"source": "user"})
    bad = await hass.config_entries.flow.async_configure(
        result["flow_id"], {"name": "TV", "host": "127.0.0.1", "port": 17980, "token": "WRONG"})
    assert bad["errors"] == {"base": "invalid_auth"}
    done = await hass.config_entries.flow.async_configure(
        result["flow_id"], {"name": "TV", "host": "127.0.0.1", "port": 17980, "token": "testcode"})
    assert done["type"] == "create_entry"
    await hass.async_block_till_done()
    entry = done["result"]
    hook = webhook.async_generate_path(entry.data["webhook_id"])

    events = []
    hass.bus.async_listen("navet_popup_action", events.append)
    task = hass.async_create_task(hass.services.async_call(
        "navet_popup", "show",
        {"title": "Door", "buttons": [{"id": "open", "label": "Open"}], "wait": True},
        blocking=True, return_response=True))
    sent = await hass.async_add_executor_job(received, tv, "/notify")
    assert sent["callback_url"] == "http://192.168.1.2:8123" + hook
    assert sent["buttons"] == [{"id": "open", "label": "Open"}]

    client = await hass_client_no_auth()
    await client.post(hook, json={"id": sent["id"], "action": "open", "token": "BAD"})
    assert not events
    await client.post(hook, json={"id": sent["id"], "action": "open", "token": "TESTCODE"})
    assert await task == {"id": sent["id"], "action": "open", "tv": "TV"}
    await hass.async_block_till_done()
    assert events[0].data["action"] == "open" and events[0].data["device_id"]
    states = {s.entity_id: s.state for s in hass.states.async_all()}
    assert states["sensor.tv_last_answer"] == "open", states

    hass.states.async_set("camera.door", "idle")
    await hass.services.async_call("navet_popup", "show",
                                   {"camera_entity": "camera.door", "duration": 0}, blocking=True)
    sent = await hass.async_add_executor_job(received, tv, "/notify")
    assert "/api/camera_proxy_stream/camera.door?authSig=" in sent["video_url"]
    assert sent["video_type"] == "mjpeg" and sent["buttons"][0]["id"] == "ok"

    await hass.services.async_call("navet_popup", "dismiss", {}, blocking=True)
    assert await hass.async_add_executor_job(received, tv, "/dismiss") == {"id": ""}

    # Both blueprints must be accepted and the automation must reach the TV.
    dest = Path(hass.config.path("blueprints/automation/navet_popup"))
    shutil.copytree(ROOT / "blueprints/automation/navet_popup", dest, dirs_exist_ok=True)
    autos = [{"alias": name, "use_blueprint": {"path": f"navet_popup/{name}.yaml", "input": {
        "trigger_": [{"trigger": "event", "event_type": name}], "title": name, "label1": "A", "label2": "B",
        "do1": [{"event": "picked_a"}], "do2": [{"event": "picked_b"}]}}}
        for name in ("ask_and_act_en", "fraga_och_agera_sv")]
    assert await async_setup_component(hass, "automation", {"automation": autos})
    await hass.async_block_till_done()
    picked = []
    hass.bus.async_listen("picked_b", picked.append)
    for name in ("ask_and_act_en", "fraga_och_agera_sv"):
        hass.bus.async_fire(name)
        sent = await hass.async_add_executor_job(received, tv, "/notify")
        assert [b["label"] for b in sent["buttons"]] == ["A", "B"]
        await client.post(hook, json={"id": sent["id"], "action": "choice2", "token": "TESTCODE"})
        await hass.async_block_till_done()
    assert len(picked) == 2
    # Templates: built in, own, variables and overrides.
    hass.config.language = "en"
    await hass.services.async_call("navet_popup", "show", {"template": "Doorbell"}, blocking=True)
    sent = await hass.async_add_executor_job(received, tv, "/notify")
    assert sent["size"] == "large" and sent["buttons"][0]["id"] == "coming"
    await hass.services.async_call("navet_popup", "save_template",
                                   {"name": "Hi", "title": "Hi {who}", "position": "center"}, blocking=True)
    await hass.services.async_call("navet_popup", "show",
                                   {"template": "Hi", "variables": {"who": "Anna"}, "duration": 5}, blocking=True)
    sent = await hass.async_add_executor_job(received, tv, "/notify")
    assert (sent["title"], sent["position"], sent["duration"]) == ("Hi Anna", "center", 5), sent
    await hass.services.async_call("navet_popup", "delete_template", {"name": "Hi"}, blocking=True)
    with pytest.raises(Exception):
        await hass.services.async_call("navet_popup", "show", {"template": "Hi"}, blocking=True)

    # A TV that announces itself only asks for the pairing code.
    found = SimpleNamespace(host="127.0.0.1", port=17980, name="Navet Popup X._navetpopup._tcp.local.",
                            properties={"id": "FAKE2"})
    step = await hass.config_entries.flow.async_init("navet_popup", context={"source": "zeroconf"}, data=found)
    assert step["step_id"] == "pair"
    added = await hass.config_entries.flow.async_configure(step["flow_id"], {"name": "Two", "token": "TESTCODE"})
    assert added["type"] == "create_entry"
    await hass.async_block_till_done()
    assert await hass.config_entries.async_unload(entry.entry_id)
