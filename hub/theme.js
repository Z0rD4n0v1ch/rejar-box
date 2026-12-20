// The local Android asset server and offline cache serve complete files, not byte ranges.
window.menuTheme = (() => {
  const song = new Audio();
  song.loop = true;
  song.volume = 0;
  let enabled = true, leaving = false, frame = 0;
  try { enabled = localStorage.getItem('rejar:muted') !== 'true'; } catch {}
  const wanted = () => enabled && !leaving && !document.hidden;
  function fade(to, ms) {
    cancelAnimationFrame(frame);
    const from = song.volume, start = performance.now();
    function step(now) {
      const t = Math.max(0, Math.min(1, (now - start) / ms));
      song.volume = from + (to - from) * t;
      if (t < 1) frame = requestAnimationFrame(step);
      else if (!to) song.pause();
    }
    frame = requestAnimationFrame(step);
  }
  function stop() {
    cancelAnimationFrame(frame);
    song.pause();
    song.volume = 0;
  }
  function start() {
    if (!wanted() || !song.src || !song.paused) return;
    // Browsers may require the next user gesture to allow playback.
    song.play().catch(() => {});
  }
  song.addEventListener('playing', () => {
    if (wanted()) fade(.45, 1050);
    else stop();
  });
  async function load() {
    const url = 'hub/rejar-box.mp3';
    try {
      const res = await fetch(url);
      if (!res.ok) throw Error(res.status);
      song.src = URL.createObjectURL(await res.blob());
    } catch { song.src = url; }
    start();
  }
  function set(on) {
    enabled = on;
    try { localStorage.setItem('rejar:muted', JSON.stringify(!on)); } catch {}
    if (!enabled) fade(0, 120);
    else if (!song.paused && wanted()) fade(.45, 400);
    else start();
  }
  function leave() {
    leaving = true;
    fade(0, 210);
  }
  for (const event of ['pointerup','click','keydown','focus']) addEventListener(event, start);
  addEventListener('pagehide', stop);
  addEventListener('pageshow', () => { leaving = false; start(); });
  document.addEventListener('visibilitychange', () => document.hidden ? stop() : start());
  const pause = window.rejarPause;
  window.rejarPause = () => { stop(); pause?.(); };
  load();
  return { set, leave, get enabled() { return enabled; } };
})();
