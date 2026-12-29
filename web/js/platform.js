// Where the app runs: a browser (also installed on Windows, macOS, iPhone, Android), or YouTube Playables.
// YouTube allows no requests to other servers and only its own save, so there is no account there.
const yt = globalThis.ytgame?.IN_PLAYABLES_ENV ? globalThis.ytgame : null;
export const onYouTube = !!yt;
const KEY = 'speako';

export const disk = yt ? {
  load: () => yt.game.loadData(),
  save: text => yt.game.saveData(text),
} : {
  load: async () => localStorage.getItem(KEY),
  save: async text => localStorage.setItem(KEY, text),
};
export const onOtherTab = f => { if (!yt) addEventListener('storage', e => { if (e.key === KEY && e.newValue) f(e.newValue); }); };
export const shown = () => yt?.game.firstFrameReady();
export const ready = () => yt?.game.gameReady();
export const score = value => yt?.engagement.sendScore({ value }).catch(() => {});

let audioOn = yt ? yt.system.isAudioEnabled() : true;
export const canPlay = () => audioOn;
/** [stop]: YouTube paused the app or muted it. */
export function onSilence(stop) {
  yt?.system.onAudioEnabledChange(on => { audioOn = on; if (!on) stop(); });
  yt?.system.onPause(() => { audioOn = false; stop(); });
  yt?.system.onResume(() => { audioOn = yt.system.isAudioEnabled(); });
}
