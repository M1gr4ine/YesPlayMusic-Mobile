(function () {
  'use strict';

  function svg(name, contents, paint) {
    return `<svg class="ypm-glyph" data-glyph="${name}" viewBox="0 0 24 24" aria-hidden="true" focusable="false" ${paint}>${contents}</svg>`;
  }

  function outline(name, contents, width = 1.8) {
    return svg(name, contents, `fill="none" stroke="currentColor" stroke-width="${width}"`);
  }

  function themed(name, material, classic, width) {
    return outline(name,
      `<g class="glyph-material">${material}</g>
       <g class="glyph-expressive" display="none">${classic}</g>`,
      width);
  }

  function solid(name, contents) {
    return svg(name, contents, 'fill="currentColor" stroke="none"');
  }

  // Each shape follows the same four rounded corners in the same order so CSS d can interpolate.
  const play = 'M8.8 5.2 L18.6 10.85 Q19.6 11.43 19.6 11.9 L19.6 12.1 Q19.6 12.57 18.6 13.15 L8.8 18.8 Q7 19.85 7 17.8 L7 6.2 Q7 4.15 8.8 5.2 Z';
  const pauseStart = 'M7.75 4.5 L9.25 4.5 Q10.6 4.5 10.6 5.85 L10.6 18.15 Q10.6 19.5 9.25 19.5 L7.75 19.5 Q6.4 19.5 6.4 18.15 L6.4 5.85 Q6.4 4.5 7.75 4.5 Z';
  const pauseEnd = 'M14.75 4.5 L16.25 4.5 Q17.6 4.5 17.6 5.85 L17.6 18.15 Q17.6 19.5 16.25 19.5 L14.75 19.5 Q13.4 19.5 13.4 18.15 L13.4 5.85 Q13.4 4.5 14.75 4.5 Z';
  const skip = '<path d="M5.2 5.8a1.35 1.35 0 0 1 2.03-1.17l10 6.2a1.35 1.35 0 0 1 0 2.34l-10 6.2a1.35 1.35 0 0 1-2.03-1.17z"/><rect x="18.25" y="4.5" width="2.55" height="15" rx="1.275"/>';

  window.YPMIcons = {
    listen: themed('listen',
      '<path d="M4.5 10.6 12 4l7.5 6.6v8.1a1.8 1.8 0 0 1-1.8 1.8H6.3a1.8 1.8 0 0 1-1.8-1.8z"/><path d="M9.2 20.5v-6.2h5.6v6.2"/>',
      '<path d="M4.4 13v-1.7a7.6 7.6 0 0 1 15.2 0V13"/><rect x="3.5" y="12" width="4.7" height="7.5" rx="2.15"/><rect x="15.8" y="12" width="4.7" height="7.5" rx="2.15"/><path class="glyph-nav-detail" d="M12 11.8v5"/>'),
    browse: outline('browse', '<circle cx="12" cy="12" r="8.5"/><path d="m15.6 8.4-2.3 5-4.9 2.2 2.2-4.9z"/>'),
    library: themed('library',
      '<path d="M5 4.5h13.5A1.5 1.5 0 0 1 20 6v13.5H6.5A1.5 1.5 0 0 1 5 18z"/><path d="M5 18.5a2 2 0 0 1 2-2h13M8 8h8M8 11.5h8"/>',
      '<rect x="3.6" y="4.5" width="3.3" height="15" rx="1"/><rect x="9.2" y="4.5" width="3.3" height="15" rx="1"/><rect x="16.8" y="4.5" width="3.3" height="15" rx="1" transform="rotate(-13 18.45 12)"/><path class="glyph-nav-detail" d="M4 8h2.5M9.6 15.8h2.5"/>'),
    search: themed('search',
      '<circle cx="10.7" cy="10.7" r="6.7"/><path d="m15.7 15.7 4.1 4.1"/>',
      '<circle cx="10.4" cy="10.4" r="6.6"/><path d="m15.2 15.2 4.9 4.9"/><path class="glyph-nav-detail" d="M7.2 10.1a3.35 3.35 0 0 1 3.1-3"/>'),
    play: solid('play', `<path d="${play}"/>`),
    pause: solid('pause', `<path d="${pauseStart} ${pauseEnd}"/>`),
    toggle: solid('toggle',
      `<path class="glyph-toggle-start" d="${play}" style="--pause-path:path('${pauseStart}')"/>
       <path class="glyph-toggle-end" d="${play}" opacity="0" style="--pause-path:path('${pauseEnd}')"/>
       <path class="glyph-toggle-static-pause" d="${pauseStart} ${pauseEnd}" display="none"/>`),
    next: solid('next', skip),
    previous: solid('previous', `<g transform="translate(24 0) scale(-1 1)">${skip}</g>`),
    shuffle: outline('shuffle',
      '<g stroke-linecap="round" stroke-linejoin="round"><path d="M4 6.5h2.15c5.25 0 5.05 11 10.7 11H20m-3-3 3 3-3 3M4 17.5h2.15c1.45 0 2.35-.65 3.25-1.9M14.4 8.8c.74-1.3 1.56-2.3 2.8-2.3H20m-3-3 3 3-3 3"/></g>'),
    order: outline('order',
      '<g stroke-linecap="round" stroke-linejoin="round"><path d="M4 6.3h9M4 11.95h9M4 17.6h5.7M17.8 5.8V19m-3.1-3.1 3.1 3.1 3.1-3.1"/></g>'),
    repeat: outline('repeat',
      '<g stroke-linecap="round" stroke-linejoin="round"><path d="m16.6 3.9 3.3 3.3-3.3 3.3M4.2 11V9.5a2.3 2.3 0 0 1 2.3-2.3h13.4M7.4 20.1l-3.3-3.3 3.3-3.3M19.8 13v1.5a2.3 2.3 0 0 1-2.3 2.3H4.1"/></g>'),
    more: themed('more',
      '<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>',
      '<g fill="currentColor" stroke="none"><circle class="glyph-more-start" cx="5.25" cy="12" r="1.65"/><circle cx="12" cy="12" r="1.65"/><circle class="glyph-more-end" cx="18.75" cy="12" r="1.65"/></g>',
      2),
    lock: themed('lock',
      '<rect x="5" y="10.5" width="14" height="10" rx="2.5"/><path d="M8 10.5V8a4 4 0 0 1 8 0v2.5"/>',
      '<rect x="5" y="10.6" width="14" height="10" rx="2.9"/><path d="M8 10.6V8a4 4 0 0 1 8 0v2.6M12 14.8v1.8"/>'),
    unlock: themed('unlock',
      '<rect x="5" y="10.5" width="14" height="10" rx="2.5"/><path d="M8 10.5V8a4 4 0 0 1 7.7-1.5"/>',
      '<rect x="5" y="10.6" width="14" height="10" rx="2.9"/><path d="M8 10.6V8.1a4 4 0 0 1 7.75-1.4M12 14.8v1.8"/>'),
    close: themed('close',
      '<path d="m6 6 12 12M18 6 6 18"/>',
      '<path d="m6.8 6.8 10.4 10.4m0-10.4L6.8 17.2"/>'),
    back: themed('back',
      '<path d="m15 5-7 7 7 7"/>',
      '<path d="m10.7 6.5-5.5 5.5 5.5 5.5M5.2 12h13.6"/>',
      2),
    down: outline('down', '<path d="m6.4 9.6 5.6 5.6 5.6-5.6" stroke-linecap="round" stroke-linejoin="round"/>', 2),
    heart: outline('heart',
      '<path d="M12 20.1c-2-1.28-8.4-5.34-8.4-10.3 0-2.64 1.85-4.58 4.38-4.58 1.8 0 3.19.86 4.02 2.37.83-1.51 2.22-2.37 4.02-2.37 2.53 0 4.38 1.94 4.38 4.58 0 4.96-6.4 9.02-8.4 10.3Z" stroke-linejoin="round"/>'),
    music: themed('music',
      '<path d="M9 18V5l11-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="17" cy="16" r="3"/>',
      '<path d="M9.3 16.9V6.3l10.5-2.4V15M9.3 9.65l10.5-2.4"/><ellipse cx="6.65" cy="17.3" rx="2.65" ry="2.1" transform="rotate(-15 6.65 17.3)"/><ellipse cx="17.15" cy="15.4" rx="2.65" ry="2.1" transform="rotate(-15 17.15 15.4)"/>',
      1.7),
    queue: themed('queue',
      '<path d="M4 6.5h12M4 11.5h12M4 16.5h7"/><path d="m16 15 4 3-4 3z"/>',
      '<path d="M4.3 5.8h15.3M4.3 11.8h10.2M4.3 17.8h6.4"/><path fill="currentColor" stroke="none" d="M15.5 15.2a.85.85 0 0 1 1.3-.73l3.1 1.9a.85.85 0 0 1 0 1.46l-3.1 1.9a.85.85 0 0 1-1.3-.73z"/>'),
    lyrics: outline('lyrics',
      '<g stroke-linecap="round" stroke-linejoin="round"><path d="M6 4.6h12a2 2 0 0 1 2 2v8.9a2 2 0 0 1-2 2h-4.8L9 20.3v-2.8H6a2 2 0 0 1-2-2V6.6a2 2 0 0 1 2-2Z"/><path d="M8 9.3h8M8 13.1h5.1"/></g>'),
    artist: themed('artist',
      '<circle cx="12" cy="8" r="4"/><path d="M4.5 20.5a7.5 7.5 0 0 1 15 0"/>',
      '<circle cx="12" cy="8" r="3.8"/><path d="M4.8 19.7v-.2c0-2.85 2.92-5.2 7.2-5.2s7.2 2.35 7.2 5.2v.2"/>'),
    album: themed('album',
      '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="2.5"/>',
      '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="2.15"/><path d="M12 6.3a5.7 5.7 0 0 0-5.7 5.7m5.7 5.7a5.7 5.7 0 0 0 5.7-5.7" stroke-width="1.1" opacity=".62"/>'),
    listAdd: themed('listAdd',
      '<path d="M4 6.5h11M4 11.5h11M4 16.5h7"/><path d="M17.5 13v7M14 16.5h7"/>',
      '<path d="M4.3 5.8h14.9M4.3 11.8h10.2M4.3 17.8h6.4M17.9 14.6v6.4m-3.2-3.2h6.4"/>')
  };
}());
