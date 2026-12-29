// Navet Popup card: compose, test and save popups without YAML.
const TXT = {
  en: { card: "Navet Popup", tpl: "Template", none: "(none)", save: "Save as template", del: "Delete",
    name: "Name of the template", title: "Title", message: "Message", tv: "TV", all: "All TVs",
    pos: "Position", size: "Size", style: "Style", secs: "Seconds (0 = stays)", choice: "Choice",
    camera: "Camera", send: "Show popup", wait: "Waiting for the answer…", answer: "Answer", saved: "Saved", sent: "Sent" },
  sv: { card: "Navet Popup", tpl: "Mall", none: "(ingen)", save: "Spara som mall", del: "Ta bort",
    name: "Namn på mallen", title: "Rubrik", message: "Meddelande", tv: "TV", all: "Alla TV",
    pos: "Placering", size: "Storlek", style: "Stil", secs: "Sekunder (0 = ligger kvar)", choice: "Val",
    camera: "Kamera", send: "Visa popup", wait: "Väntar på svar…", answer: "Svar", saved: "Sparad", sent: "Skickad" },
};
const POS = ["top_left", "top_center", "top_right", "center_left", "center", "center_right",
  "bottom_left", "bottom_center", "bottom_right"];

const SV = { top_left: "Uppe vänster", top_center: "Uppe mitten", top_right: "Uppe höger",
  center_left: "Mitten vänster", center: "Mitten", center_right: "Mitten höger", bottom_left: "Nere vänster",
  bottom_center: "Nere mitten", bottom_right: "Nere höger", small: "Liten", medium: "Mellan", large: "Stor",
  fullscreen: "Helskärm", banner: "Textremsa", info: "Info", success: "Klart", warning: "Varning", alarm: "Larm" };
const EN = (v) => (v[0].toUpperCase() + v.slice(1)).replace("_", " ");

class NavetPopupCard extends HTMLElement {
  static getStubConfig() { return {}; }
  setConfig(config) { this._config = config; }
  getCardSize() { return 10; }

  set hass(hass) {
    this._hass = hass;
    if (!this._built) { this._built = true; this._build(); }
  }

  get t() { return TXT[(this._hass.language || "en").startsWith("sv") ? "sv" : "en"]; }

  _el(tag, parent, props = {}) {
    const e = Object.assign(document.createElement(tag), props);
    parent.appendChild(e);
    return e;
  }

  _field(parent, label, tag = "input", props = {}) {
    const wrap = this._el("label", parent);
    this._el("span", wrap, { textContent: label });
    return this._el(tag, wrap, props);
  }

  _options(select, pairs) {
    const old = select.value;
    select.textContent = "";
    for (const [value, text] of pairs) this._el("option", select, { value, textContent: text });
    if (pairs.some(([v]) => v === old)) select.value = old;
  }

  async _build() {
    const t = this.t;
    const root = this.attachShadow({ mode: "open" });
    this._el("style", root, { textContent: `
      ha-card{padding:16px;display:block} h2{margin:0 0 8px;font-size:20px}
      label{display:block;margin:8px 0} span{display:block;font-size:12px;color:var(--secondary-text-color)}
      input,select,textarea{width:100%;box-sizing:border-box;padding:8px;border-radius:6px;font:inherit;
        border:1px solid var(--divider-color);background:var(--card-background-color);color:var(--primary-text-color)}
      .row{display:flex;gap:8px}.row>*{flex:1}
      button{padding:8px 14px;border-radius:6px;border:0;cursor:pointer;margin:4px 4px 0 0;
        background:var(--primary-color);color:var(--text-primary-color,#fff);font:inherit}
      p{min-height:1.2em;margin:8px 0 0}` });
    const card = this._el("ha-card", root);
    this._el("h2", card, { textContent: this._config.title || t.card });
    const f = (this._f = {});
    f.tpl = this._field(card, t.tpl, "select");
    f.title = this._field(card, t.title);
    f.message = this._field(card, t.message, "textarea", { rows: 2 });
    let row = this._el("div", card, { className: "row" });
    f.tv = this._field(row, t.tv, "select");
    f.position = this._field(row, t.pos, "select");
    row = this._el("div", card, { className: "row" });
    f.size = this._field(row, t.size, "select");
    f.style = this._field(row, t.style, "select");
    row = this._el("div", card, { className: "row" });
    f.duration = this._field(row, t.secs, "input", { type: "number", min: 0, value: 30 });
    f.camera = this._field(row, t.camera, "select");
    row = this._el("div", card, { className: "row" });
    f.choices = [1, 2, 3, 4].map((n) => this._field(row, `${t.choice} ${n}`));
    const sv = (this._hass.language || "en").startsWith("sv");
    const named = (values) => values.map((v) => [v, sv ? SV[v] : EN(v)]);
    this._options(f.position, named(POS));
    f.position.value = "top_right";
    this._options(f.size, named(["small", "medium", "large", "fullscreen", "banner"]));
    f.size.value = "medium";
    this._options(f.style, named(["info", "success", "warning", "alarm"]));
    this._options(f.camera, [["", t.none], ...Object.keys(this._hass.states)
      .filter((id) => id.startsWith("camera.")).sort().map((id) => [id, id])]);
    f.tpl.addEventListener("change", () => this._load());
    this._el("button", card, { textContent: t.send, onclick: () => this._run(() => this._send()) });
    f.name = this._field(card, t.name);
    this._el("button", card, { textContent: t.save, onclick: () => this._run(() => this._save()) });
    this._el("button", card, { textContent: t.del, onclick: () => this._run(() => this._delete()) });
    this._status = this._el("p", card);
    await this._run(() => this._refresh());
  }

  async _run(fn) {
    try { await fn(); } catch (err) { this._status.textContent = "⚠ " + (err.message || err); }
  }

  async _refresh() {
    this._data = await this._hass.callWS({ type: "navet_popup/data" });
    this._options(this._f.tpl, [["", this.t.none],
      ...Object.keys(this._data.templates).map((n) => [n, n])]);
    this._options(this._f.tv, [["", this.t.all], ...this._data.tvs.map((v) => [v.device_id, v.name])]);
  }

  // Fill the form from a template. Fields without a form control are kept as they are.
  _load() {
    const f = this._f, name = f.tpl.value;
    const data = name ? this._data.templates[name].data : {};
    this._extra = { ...data };
    f.name.value = name;
    f.title.value = data.title || "";
    f.message.value = data.message || "";
    f.position.value = data.position || "top_right";
    f.size.value = data.size || "medium";
    f.style.value = data.style || "info";
    f.duration.value = data.duration ?? 30;
    f.camera.value = data.camera_entity || "";
    const buttons = data.buttons || [];
    f.choices.forEach((c, i) => {
      const b = buttons[i];
      c.value = b ? (typeof b === "string" ? b : b.label || b.id) : "";
    });
  }

  _popup() {
    const f = this._f;
    const d = { ...(this._extra || {}), title: f.title.value, message: f.message.value,
      position: f.position.value, size: f.size.value, style: f.style.value,
      duration: Number(f.duration.value) || 0 };
    delete d.camera_entity;
    delete d.buttons;
    delete d.device_id;
    if (f.camera.value) d.camera_entity = f.camera.value;
    if (f.tv.value) d.device_id = [f.tv.value];
    const old = (this._extra && this._extra.buttons) || [];
    const buttons = [];
    f.choices.forEach((c, i) => {
      const label = c.value.trim();
      if (!label) return;
      const b = typeof old[i] === "object" ? old[i] : { id: `choice${i + 1}` };
      buttons.push({ ...b, label });
    });
    if (buttons.length) d.buttons = buttons;
    return d;
  }

  async _send() {
    const d = this._popup();
    if (!d.buttons && d.duration > 0) {
      await this._hass.callService("navet_popup", "show", d);
      this._status.textContent = this.t.sent;
      return;
    }
    this._status.textContent = this.t.wait;
    const wait = d.duration > 0 ? Math.min(d.duration + 5, 3600) : 300;
    const result = await this._hass.callService("navet_popup", "show",
      { ...d, wait: true, wait_timeout: wait }, undefined, false, true);
    this._status.textContent = `${this.t.answer}: ${result.response.action}`;
  }

  async _save() {
    const name = this._f.name.value.trim();
    if (!name) { this._f.name.focus(); return; }
    await this._hass.callService("navet_popup", "save_template", { ...this._popup(), name });
    await this._refresh();
    this._f.tpl.value = name;
    this._status.textContent = this.t.saved;
  }

  async _delete() {
    const name = this._f.tpl.value;
    if (!name) return;
    await this._hass.callService("navet_popup", "delete_template", { name });
    this._f.tpl.value = "";
    await this._refresh();
    this._load();
    this._status.textContent = "";
  }
}

if (!customElements.get("navet-popup-card")) {
  customElements.define("navet-popup-card", NavetPopupCard);
  window.customCards = window.customCards || [];
  window.customCards.push({ type: "navet-popup-card", name: "Navet Popup",
    description: "Compose, test and save TV popups" });
}
