const SECOND_PART_MS = 900;
const TICK_MS = 250;
const MESSAGE_MS = 5000;

const page = document.body;
const snackbar = document.querySelector('.snackbar');
const languageButton = document.querySelector('.language');

let language = 'en';
const t = (english) => (language === 'es' && SPANISH[english]) || english;

const players = Object.fromEntries(['speaker', 'headphones'].map((id) => {
  const box = document.querySelector(`[data-player="${id}"]`);
  const progress = box.querySelector('.progress i');
  return [id, {
    id,
    box,
    progress,
    name: box.querySelector('b').textContent,
    title: box.querySelector('.title').textContent,
    artist: box.querySelector('.artist').textContent,
    position: parseFloat(progress.style.width),
    isPlaying: true,
    status: null,
  }];
}));
const { speaker, headphones } = players;
let message = null;
let waiting = null;
let leaving = null;

function draw(player) {
  const { box, isPlaying, status } = player;
  box.classList.toggle('playing', isPlaying);
  box.classList.toggle('blocked', status === 'not connected');
  box.querySelector('.title').textContent = t(player.title);
  box.querySelector('b').textContent = t(player.name);
  box.querySelector('.artist').textContent = t(status ?? player.artist);
  box.querySelector('.status use').setAttribute('href', status === 'not connected' ? '#headset-off' : `#${player.id}`);
  box.querySelector('.toggle use').setAttribute('href', isPlaying ? '#pause' : '#play-arrow');
  box.querySelector('.toggle').setAttribute('aria-label', `${t(isPlaying ? 'Pause' : 'Play')}: ${t(player.name)}`);
}

function set(player, isPlaying, status = null) {
  Object.assign(player, { isPlaying, status });
  draw(player);
}

function drawMessage() {
  const button = snackbar.querySelector('button');
  snackbar.hidden = !message;
  if (!message) return;
  snackbar.querySelector('span').textContent = t(message.text);
  button.textContent = t(message.action);
  button.hidden = !message.action;
  button.onclick = message.onAction;
}

function show(next) {
  message = next;
  drawMessage();
}

/** A message with an action stays until it's used, because the scene is waiting for it. */
function say(text, action = '', onAction = null) {
  clearTimeout(leaving);
  if (!action) leaving = setTimeout(() => show(null), MESSAGE_MS);
  show({ text, action, onAction });
}

const reword = (text) => show({ ...message, text });
const bothPlay = () => [speaker, headphones].forEach((player) => set(player, true));

/** What happens a moment after playing each track. */
const SCENES = {
  duo: () => say('Playing on both'),
  repeat: () => {
    speaker.position = 0;
    say('Again? Again');
  },
  call: () => {
    set(speaker, false, 'paused by a call');
    set(headphones, false, 'paused by a call');
    say('Grandma is on the phone', 'Hang up', () => {
      set(speaker, false);
      set(headphones, true);
      say('Yours goes on. The speaker never starts by itself');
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
    say('The video plays on your headphones', 'Close it', () => say('Press play to go on with yours'));
  },
  timer: () => {
    set(speaker, false, 'sleep timer');
    say('Shh. The speaker has stopped, and yours keeps going');
  },
  limit: () => say('Speaker volume limit: 50%. Press all you want'),
  resume: () => {
    players[page.dataset.target].position = 62;
    say('Right where you left it');
  },
};

function play(track) {
  const player = players[page.dataset.target];
  clearTimeout(waiting);
  show(null);
  document.querySelector('.track.current')?.classList.remove('current');
  track.classList.add('current');
  bothPlay();
  player.box.querySelector('img').src = 'images/icon.svg';
  Object.assign(player, { title: track.dataset.title, artist: 'DadPlayer', position: 0 });
  draw(player);
  waiting = setTimeout(SCENES[track.dataset.scene], SECOND_PART_MS);
}

function toggle(player) {
  if (player.status === 'not connected') return reword('Connect your Bluetooth headphones and press play');
  if (player.status === 'paused by a call') return reword('Grandma first');
  set(player, !player.isPlaying);
}

/** The texts of the page that never change, with the way to write each one. The players and the messages are drawn apart. */
function fixedTexts() {
  const texts = [{ english: document.title, write: (text) => { document.title = text; } }];
  const walker = document.createTreeWalker(page, NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    const node = walker.currentNode;
    const english = node.data.trim();
    if (english && !node.parentElement.closest('.dock, .language')) texts.push({ english, write: (text) => { node.data = text; } });
  }
  for (const attribute of ['alt', 'aria-label']) {
    for (const element of document.querySelectorAll(`main [${attribute}], .bar a[${attribute}]`)) {
      const english = element.getAttribute(attribute);
      if (english) texts.push({ english, write: (text) => element.setAttribute(attribute, text) });
    }
  }
  return texts;
}

for (const track of document.querySelectorAll('.track')) {
  track.dataset.title = track.querySelector('strong').textContent;
  track.addEventListener('click', () => play(track));
}
const texts = fixedTexts();

function speak(chosen) {
  language = chosen;
  document.documentElement.lang = language;
  texts.forEach(({ english, write }) => write(t(english)));
  Object.values(players).forEach(draw);
  drawMessage();
  const other = language === 'es' ? { lang: 'en', label: 'View in English' } : { lang: 'es', label: 'Ver en español' };
  languageButton.lang = other.lang;
  languageButton.textContent = other.lang.toUpperCase();
  languageButton.setAttribute('aria-label', other.label);
}

/** The first of the browser's languages that the page has. */
const languageOfTheBrowser = () => navigator.languages.map((tag) => tag.slice(0, 2)).find((tag) => tag === 'es' || tag === 'en') ?? 'en';

languageButton.addEventListener('click', () => {
  speak(languageButton.lang);
  localStorage.setItem('language', language);
});
for (const player of Object.values(players)) player.box.querySelector('.toggle').addEventListener('click', () => toggle(player));
for (const choice of document.querySelectorAll('[name="target"]')) {
  choice.addEventListener('change', () => { page.dataset.target = choice.value; });
}
for (const choice of document.querySelectorAll('[name="theme"]')) {
  choice.addEventListener('change', () => { document.documentElement.dataset.theme = choice.value; });
}
const themeNow = matchMedia('(prefers-color-scheme: dark)').matches ? 'darcula' : 'material';
document.querySelector(`[name="theme"][value="${themeNow}"]`).checked = true;
speak(localStorage.getItem('language') ?? languageOfTheBrowser());

setInterval(() => {
  for (const player of Object.values(players)) {
    if (player.isPlaying) player.position = (player.position + 0.05) % 100;
    player.progress.style.width = `${player.position}%`;
  }
}, TICK_MS);
