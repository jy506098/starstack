// pages/main.ts — global page script: clock, mouse trail, nav dropdown, flash fade.
// Imported as ES module from board.html / message_board.html.

import { updateNavClock } from '../common/clock.js';
import { initMouseTrail, type MouseConfig } from '../mouse-trail/index.js';
import { initNav } from '../common/nav.js';

declare global {
    interface Window {
        updateMouseConfig?: (cfg: Partial<MouseConfig>) => void;
    }
}

function loadMouseConfig(): Promise<MouseConfig | null> {
    return fetch('/get_mouse_config')
        .then(r => r.ok ? r.json() : null)
        .then((c: MouseConfig | null) => c)
        .catch(() => null);
}

function autoFadeFlashes(): void {
    document.querySelectorAll<HTMLElement>('.flash').forEach(el => {
        setTimeout(() => {
            el.style.transition = 'opacity .5s';
            el.style.opacity = '0';
            setTimeout(() => el.remove(), 500);
        }, 4000);
    });
}

function initMain(): void {
    updateNavClock();
    setInterval(updateNavClock, 1000);

    const canvas = document.getElementById('mouseTrailCanvas') as HTMLCanvasElement | null;
    if (canvas && !canvas.classList.contains('hidden')) {
        loadMouseConfig().then(cfg => {
            if (cfg) initMouseTrail(canvas, cfg);
            else initMouseTrail(canvas);
        });
    }

    initNav();
    autoFadeFlashes();
}

initMain();