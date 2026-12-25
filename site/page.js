const SECOND_PART_MS = 900;
const TICK_MS = 250;
const MESSAGE_MS = 5000;

const page = document.body;
const snackbar = document.querySelector('.snackbar');
const players = Object.fromEntries(['speaker', 'headphones'].map((id) => {
  const box = document.querySelector(`[data-player="${id}"]`);
  const progress = box.querySelector('.progress i');
  return [id, { id, box, name: box.querySelector('b').textContent, artist: box.querySelector('.artist').textContent, progress, position: parseFloat(progress.style.width), isPlaying: true, status: null }];
}));
const { speaker, headphones } = players;
let waiting = null;
let leaving = null;

function draw(player) {
  const { box, isPlaying, status } = player;
  box.classList.toggle('playing', isPlaying);
  box.classList.toggle('blocked', status === 'not connected');
  box.querySelector('.artist').textContent = status ?? player.artist;
  box.querySelector('.status use').setAttribute('href', status === 'not connected' ? '#headset-off' : `#${player.id}`);
  box.querySelector('.toggle use').setAttribute('href', isPlaying ? '#pause' : '#play-arrow');
  box.querySelector('.toggle').setAttribute('aria-label', `${isPlaying ? 'Pause' : 'Play'}: ${player.name}`);
}

function set(player, isPlaying, status = null) {
  Object.assign(player, { isPlaying, status });
  draw(player);
}

/** A message with an action stays until it's used, because the scene is waiting for it. */
function say(text, action = '', onAction = null) {
  const button = snackbar.querySelector('button');
  clearTimeout(leaving);
  if (!action) leaving = setTimeout(() => { snackbar.hidden = true; }, MESSAGE_MS);
  reword(text);
  button.textContent = action;
  button.hidden = !action;
  button.onclick = onAction;
  snackbar.hidden = false;
}

function reword(text) {
  snackbar.querySelector('span').textContent = text;
}

const bothPlay = () => [speaker, headphones].forEach((player) => set(player, true));

/** What happens a moment after playing each track. */
const SCENES = {
  duo: () => say('Playing on both'),
  call: () => {
    set(speaker, false, 'paused by a call');
    set(headphones, false, 'paused by a call');
    say('Grandma is on the phone', 'Hang up', () => {
      bothPlay();
      say('Where were we? Both go on');
    });
  },
  disconnect: () => {
    set(headphones, false, 'not connected');
    say('Headphones disconnected. The speaker goes on', 'Connect', () => {
      set(headphones, false);
      say('Connected. Press play when you\'re ready');
    });
  },
  video: () => {
    set(headphones, false);
    say('The video plays on your headphones', 'Close it', () => say('Press play to go back to your podcast'));
  },
  timer: () => {
    set(speaker, false, 'sleep timer');
    say('Shh. The speaker has stopped, and your podcast keeps going');
  },
  limit: () => say('Speaker volume limit: 50%. Press all you want'),
  resume: () => {
    players[page.dataset.target].position = 62;
    say('Right where you left it');
  },
  music: () => say(`Playing on ${players[page.dataset.target].name}`),
};

function play(track) {
  const player = players[page.dataset.target];
  clearTimeout(waiting);
  snackbar.hidden = true;
  document.querySelector('.track.current')?.classList.remove('current');
  track.classList.add('current');
  bothPlay();
  player.box.querySelector('img').src = 'images/icon.svg';
  player.box.querySelector('.title').textContent = track.querySelector('strong').textContent;
  player.artist = 'DadPlayer';
  player.position = 0;
  draw(player);
  waiting = setTimeout(SCENES[track.dataset.scene], SECOND_PART_MS);
}

function toggle(player) {
  if (player.status === 'not connected') return reword('Connect your Bluetooth headphones and press play');
  if (player.status === 'paused by a call') return reword('It goes on when you hang up');
  set(player, !player.isPlaying);
}

for (const track of document.querySelectorAll('.track')) track.addEventListener('click', () => play(track));
for (const player of Object.values(players)) player.box.querySelector('.toggle').addEventListener('click', () => toggle(player));
for (const choice of document.querySelectorAll('[name="target"]')) {
  choice.addEventListener('change', () => { page.dataset.target = choice.value; });
}
for (const choice of document.querySelectorAll('[name="theme"]')) {
  choice.addEventListener('change', () => { document.documentElement.dataset.theme = choice.value; });
}
const themeNow = matchMedia('(prefers-color-scheme: dark)').matches ? 'darcula' : 'material';
document.querySelector(`[name="theme"][value="${themeNow}"]`).checked = true;

setInterval(() => {
  for (const player of Object.values(players)) {
    if (player.isPlaying) player.position = (player.position + 0.05) % 100;
    player.progress.style.width = `${player.position}%`;
  }
}, TICK_MS);
