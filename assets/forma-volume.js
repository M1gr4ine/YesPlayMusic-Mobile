(function (root) {
  'use strict';

  const ICON = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3.5 9h4L12 5v14l-4.5-4h-4z"/><path class="volume-waves" d="M15.5 8.5a5 5 0 010 7M18.5 5.5a9 9 0 010 13"/><path class="volume-cross" d="m16 10 4 4m0-4-4 4"/></svg>';

  function create({ button, sendCommand }) {
    if (!button || !button.parentElement || typeof sendCommand !== 'function') throw new TypeError('Volume control requires a button and command callback');
    const doc = button.ownerDocument;
    const panel = doc.createElement('section');
    panel.className = 'forma-volume-panel';
    panel.id = 'forma-volume-panel';
    panel.hidden = true;
    panel.setAttribute('aria-label', '播放音量');
    panel.innerHTML = '<div class="forma-volume-heading"><strong>播放音量</strong><output aria-hidden="true"></output></div><div class="forma-volume-controls"><button type="button" class="forma-volume-mute"></button><input type="range" min="0" max="100" step="1" aria-label="播放音量"></div>';
    button.parentElement.appendChild(panel);
    button.innerHTML = ICON;
    button.setAttribute('aria-label', '调整播放音量');
    button.setAttribute('aria-haspopup', 'true');
    button.setAttribute('aria-expanded', 'false');
    button.setAttribute('aria-controls', panel.id);
    const slider = panel.querySelector('input');
    const mute = panel.querySelector('.forma-volume-mute');
    const output = panel.querySelector('output');
    mute.innerHTML = ICON;
    let volume = 1, previousVolume = 1, pending = null, pendingUntil = 0;
    let lastSent = null, timer = null, dragging = false, restoring = false;
    const clamp = value => Math.max(0, Math.min(1, Number(value)));

    function render() {
      const percent = Math.round(volume * 100);
      slider.value = String(percent);
      slider.setAttribute('aria-valuetext', percent + '%');
      slider.style.setProperty('--volume-position', percent + '%');
      output.textContent = percent + '%';
      const muted = percent === 0;
      mute.setAttribute('aria-label', muted ? '恢复音量' : '静音');
      mute.setAttribute('aria-pressed', String(muted));
      mute.classList.toggle('is-muted', muted);
      button.classList.toggle('is-muted', muted);
    }
    function flush() {
      if (timer !== null) { root.clearTimeout(timer); timer = null; }
      const value = Math.round(volume * 100) / 100;
      if (lastSent !== null && Math.abs(lastSent - value) < .001) return;
      lastSent = value;
      pending = value;
      pendingUntil = Date.now() + 1800;
      sendCommand({ type: 'volume', value });
    }
    function queue() {
      pending = volume;
      pendingUntil = Date.now() + 1800;
      if (timer === null) timer = root.setTimeout(() => { timer = null; flush(); }, 90);
    }
    function close() {
      if (panel.hidden) return false;
      if (dragging || timer !== null) flush();
      dragging = false;
      panel.hidden = true;
      button.setAttribute('aria-expanded', 'false');
      if (panel.contains(doc.activeElement)) {
        restoring = true;
        button.focus({ preventScroll: true });
        restoring = false;
      }
      return true;
    }
    button.addEventListener('click', event => {
      event.stopPropagation();
      if (restoring) return;
      if (!panel.hidden) { close(); return; }
      panel.hidden = false;
      button.setAttribute('aria-expanded', 'true');
      slider.focus({ preventScroll: true });
    });
    panel.addEventListener('pointerdown', event => event.stopPropagation());
    panel.addEventListener('click', event => event.stopPropagation());
    slider.addEventListener('pointerdown', () => { dragging = true; });
    slider.addEventListener('input', () => {
      const value = clamp(Number(slider.value) / 100);
      if (!Number.isFinite(value)) return;
      volume = value;
      if (volume > 0) previousVolume = volume;
      render();
      queue();
    });
    slider.addEventListener('change', () => { dragging = false; flush(); });
    const finishDrag = () => { if (dragging) { dragging = false; flush(); } };
    slider.addEventListener('pointerup', finishDrag);
    slider.addEventListener('pointercancel', finishDrag);
    slider.addEventListener('lostpointercapture', finishDrag);
    mute.addEventListener('click', () => {
      if (volume > 0) { previousVolume = volume; volume = 0; }
      else volume = previousVolume > 0 ? previousVolume : 1;
      render();
      flush();
    });
    panel.addEventListener('keydown', event => {
      if (event.key === 'Escape') { event.preventDefault(); event.stopPropagation(); close(); }
    });
    doc.addEventListener('pointerdown', event => {
      if (!panel.hidden && !panel.contains(event.target) && !button.contains(event.target)) close();
    }, true);
    render();
    return {
      sync(media) {
        const value = media && media.volume;
        if (value === null || value === undefined || !Number.isFinite(Number(value))) return;
        const next = clamp(value);
        if (dragging || timer !== null) return;
        if (pending !== null && Math.abs(pending - next) > .015 && Date.now() < pendingUntil) return;
        if (pending !== null && Date.now() >= pendingUntil) pending = null;
        lastSent = next;
        volume = next;
        if (volume > 0) previousVolume = volume;
        render();
      },
      close
    };
  }
  root.YPMVolume = { create };
})(window);
