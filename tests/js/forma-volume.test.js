'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

class Element {
  constructor(doc) {
    this.ownerDocument = doc; this.listeners = {}; this.attrs = {}; this.children = [];
    this.hidden = false; this.value = ''; this.textContent = ''; this.parentElement = null;
    this.style = { values: {}, setProperty(name, value) { this.values[name] = value; } };
    this.classList = { values: new Set(), toggle(name, value) { value ? this.values.add(name) : this.values.delete(name); } };
  }
  set innerHTML(value) {
    this.html = value;
    if (value.includes('forma-volume-heading')) {
      this.output = new Element(this.ownerDocument);
      this.mute = new Element(this.ownerDocument);
      this.slider = new Element(this.ownerDocument);
      this.appendChild(this.output); this.appendChild(this.mute); this.appendChild(this.slider);
    }
  }
  get innerHTML() { return this.html; }
  appendChild(child) { this.children.push(child); child.parentElement = this; }
  querySelector(query) { return query === 'input' ? this.slider : query === 'output' ? this.output : this.mute; }
  setAttribute(name, value) { this.attrs[name] = String(value); }
  getAttribute(name) { return this.attrs[name]; }
  addEventListener(name, listener) { (this.listeners[name] ||= []).push(listener); }
  focus() { this.ownerDocument.activeElement = this; }
  contains(child) { return child === this || this.children.some(c => c.contains(child)); }
  fire(name, extras = {}) {
    const event = { target: this, stopPropagation() {}, preventDefault() {}, ...extras };
    for (const fn of this.listeners[name] || []) fn(event);
    return event;
  }
}
function setup() {
  const pending = new Map(); let id = 0, now = 1000;
  const doc = { activeElement: null, listeners: {}, createElement() { return new Element(this); },
    addEventListener(name, fn) { (this.listeners[name] ||= []).push(fn); } };
  const parent = new Element(doc), button = new Element(doc); parent.appendChild(button);
  const window = { setTimeout(fn) { pending.set(++id, fn); return id; }, clearTimeout(id) { pending.delete(id); } };
  const commands = [];
  const FakeDate = { now: () => now };
  vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../assets/forma-volume.js'), 'utf8'), { window, Date: FakeDate });
  const control = window.YPMVolume.create({ button, sendCommand: command => commands.push({ ...command }) });
  const panel = parent.children[1];
  return { button, panel, slider: panel.slider, mute: panel.mute, control, commands, pending, doc,
    advance(ms) { now += ms; }, flushTimers() { for (const [key, fn] of [...pending]) { pending.delete(key); fn(); } } };
}
test('volume drag is throttled and commits its final value while ignoring stale snapshots', () => {
  const t = setup(); t.control.sync({ volume: 0.8 }); t.button.fire('click');
  assert.equal(t.panel.hidden, false);
  assert.equal(t.doc.activeElement, t.slider);
  t.slider.fire('pointerdown');
  for (const value of ['70', '60', '40']) { t.slider.value = value; t.slider.fire('input'); }
  assert.equal(t.commands.length, 0);
  t.control.sync({ volume: 0.8 }); assert.equal(t.slider.value, '40');
  t.flushTimers(); assert.deepEqual(t.commands, [{ type: 'volume', value: 0.4 }]);
  t.slider.value = '30'; t.slider.fire('input'); t.slider.fire('pointerup');
  assert.deepEqual(t.commands.at(-1), { type: 'volume', value: 0.3 });
  assert.equal(t.pending.size, 0);
  t.control.sync({ volume: 0.3 }); t.control.sync({ volume: 0.4 });
  assert.equal(t.slider.value, '30');
  t.advance(1801); t.control.sync({ volume: 0.5 }); assert.equal(t.slider.value, '50');
});
test('mute restores the previous volume and close restores focus', () => {
  const t = setup(); t.control.sync({ volume: 0.65 }); t.button.fire('click');
  t.mute.fire('click'); assert.equal(t.slider.value, '0');
  assert.equal(t.mute.getAttribute('aria-label'), '恢复音量');
  t.mute.fire('click'); assert.equal(t.slider.value, '65');
  assert.deepEqual(t.commands.map(x => x.value), [0, 0.65]);
  assert.equal(t.control.close(), true); assert.equal(t.control.close(), false);
  assert.equal(t.doc.activeElement, t.button);
  assert.equal(t.button.getAttribute('aria-expanded'), 'false');
});
test('keyboard changes flush and Escape closes without reaching the player', () => {
  const t = setup(); t.button.fire('click'); t.slider.value = '22'; t.slider.fire('input'); t.slider.fire('change');
  assert.deepEqual(t.commands, [{ type: 'volume', value: 0.22 }]);
  let prevented = false, stopped = false;
  t.panel.fire('keydown', { key: 'Escape', preventDefault() { prevented = true; }, stopPropagation() { stopped = true; } });
  assert.equal(t.panel.hidden, true); assert.ok(prevented && stopped);
});
test('outside pointer closes and commits unsent input', () => {
  const t = setup(); t.button.fire('click'); t.slider.value = '44'; t.slider.fire('input');
  for (const listener of t.doc.listeners.pointerdown) listener({ target: new Element(t.doc) });
  assert.equal(t.panel.hidden, true); assert.equal(t.commands.at(-1).value, 0.44);
});
