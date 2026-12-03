// KORE Training · video tutorial dei coach Lora e Carlo, uno per esercizio.
// La riga qui sotto la riscrive il workflow di GitHub Pages (tools/tutorials-index.js) con i video presenti
// in media/tutorial/<coach>/<id>.mp4: non serve aggiornarla a mano.
const TUTORIALS = {"lora":[],"carlo":[]};

const TUTORIAL_COACHES = { lora: 'Lora', carlo: 'Carlo' };

// coach che hanno il video per l'esercizio; quello scelto nella modalità vocale viene per primo
function tutorialCoaches(exId) {
  let pref = 'lora';
  try { pref = (localStorage.getItem('kore-voice-trainer') || 'LORA').toLowerCase(); } catch (e) { /* ignore */ }
  return Object.keys(TUTORIAL_COACHES).filter(c => (TUTORIALS[c] || []).includes(exId)).sort((a, b) => (b === pref) - (a === pref));
}

function tutorialSection(exId) {
  const list = tutorialCoaches(exId);
  if (!list.length) return section('Video tutorial') + card('<p class="muted t13">Il video di Lora e Carlo per questo esercizio è in preparazione.</p>');
  return section('Video tutorial') + list.map((c, i) =>
    `<button class="${i === 0 ? 'grad-btn' : 'out-btn'} mt8" style="width:100%${i ? ';color:var(--accent)' : ''}" data-a="tutorial" data-c="${c}" data-v="${exId}">${icon('play')} Video con ${TUTORIAL_COACHES[c]}</button>`).join('');
}

function tutorialPlayBtn(exId) {
  const c = tutorialCoaches(exId)[0];
  return c ? `<button class="icon-btn sm accent" data-a="tutorial" data-c="${c}" data-v="${exId}" aria-label="Video tutorial">${icon('play')}</button>` : '';
}

function openTutorial(coach, exId) {
  const ex = Ex.find(exId);
  if (!ex || !TUTORIAL_COACHES[coach]) return;
  closeTutorial();
  const wrap = document.createElement('div');
  wrap.className = 'tut-player';
  wrap.innerHTML = `<video src="tutorial/${coach}/${encodeURIComponent(exId)}.mp4" playsinline autoplay controls preload="auto"></video>
    <div class="tut-top"><div class="grow"><b>${esc(ex.name)}</b><small>con ${TUTORIAL_COACHES[coach]}</small></div>
    <button class="icon-btn" data-a="tutorialClose" aria-label="Chiudi">${icon('close')}</button></div>`;
  wrap.querySelector('video').addEventListener('error', () => toast('Video non disponibile offline: riprova con la connessione'));
  document.body.appendChild(wrap);
}

function closeTutorial() {
  const old = document.querySelector('.tut-player');
  if (old) { old.querySelector('video')?.pause(); old.remove(); }
}
