'use strict';

document.documentElement.classList.add('js');

const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];

// Automatically use same-origin relative URLs (/api and /uploads) when served by
// Spring Boot, a public tunnel (VS Code Ports, ngrok, Cloudflare), or cloud hosting.
// Only fall back to http://localhost:8080 when opened via Live Server (:5500/:5501) or file://
const isSeparateDevServer =
    window.location.protocol === 'file:' ||
    window.location.port === '5500' ||
    window.location.port === '5501';
const API_SERVER = isSeparateDevServer ? 'http://localhost:8080' : '';
const API_BASE = `${API_SERVER}/api`;

const GOOGLE_USER_STORAGE_KEY = 'campus-lostlink-google-user';
const LAST_GOOGLE_ACCOUNT_KEY = 'campus-lostlink-last-google-account';

let currentGoogleUser = null;
let pendingReportTypeAfterLogin = null;

// Load persisted Google user session from localStorage
function getStoredGoogleUser() {
    try {
        const raw = localStorage.getItem(GOOGLE_USER_STORAGE_KEY);
        if (!raw) return null;
        const parsed = JSON.parse(raw);
        if (parsed && parsed.email && parsed.name && parsed.token) {
            return parsed;
        }
        return null;
    } catch (e) {
        return null;
    }
}

function setStoredGoogleUser(user) {
    currentGoogleUser = user;
    try {
        if (user) {
            localStorage.setItem(GOOGLE_USER_STORAGE_KEY, JSON.stringify(user));
            localStorage.setItem(LAST_GOOGLE_ACCOUNT_KEY, JSON.stringify({
                email: user.email,
                name: user.name
            }));
        } else {
            localStorage.removeItem(GOOGLE_USER_STORAGE_KEY);
        }
    } catch (e) {
        // Ignore storage restrictions
    }
    updateGoogleAuthHeaderUI();
}

function getLastGoogleAccount() {
    try {
        const raw = localStorage.getItem(LAST_GOOGLE_ACCOUNT_KEY);
        if (!raw) return null;
        const parsed = JSON.parse(raw);
        return (parsed && parsed.email && parsed.name) ? parsed : null;
    } catch (e) {
        return null;
    }
}

function getOwnerToken() {
    return currentGoogleUser?.token || '';
}

function getInitial(name, email) {
    const src = (name || email || 'G').trim();
    return src ? src.charAt(0).toUpperCase() : 'G';
}

function updateGoogleAuthHeaderUI() {
    const btn = $('#google-auth-btn');
    const label = $('#google-auth-label');
    if (!btn || !label) return;

    const iconEl = btn.querySelector('.g-icon');
    if (currentGoogleUser) {
        label.textContent = currentGoogleUser.name;
        if (iconEl) {
            iconEl.textContent = getInitial(currentGoogleUser.name, currentGoogleUser.email);
        }
        btn.title = `Signed in as ${currentGoogleUser.name} (${currentGoogleUser.email})`;
    } else {
        label.textContent = 'Sign in with Google';
        if (iconEl) {
            iconEl.textContent = 'G';
        }
        btn.title = 'Sign in with your Google Account';
    }
}

// Extract readable error messages from backend responses
async function getApiError(response, fallback) {
    let body = '';

    try {
        body = await response.text();
    } catch (error) {
        return fallback;
    }

    if (!body) {
        return fallback;
    }

    try {
        const data = JSON.parse(body);
        return data.error || data.message || fallback;
    } catch (error) {
        return body;
    }
}

// Verify or restore the user's persistent Google login session on every page load
async function restoreGoogleSession() {
    const saved = getStoredGoogleUser();
    if (!saved) {
        currentGoogleUser = null;
        updateGoogleAuthHeaderUI();
        return;
    }

    currentGoogleUser = saved;
    updateGoogleAuthHeaderUI();

    try {
        // Verify with backend; if the database was reset (e.g. cloud redeploy), automatically re-register their Google account
        const meRes = await fetch(`${API_BASE}/auth/me`, {
            headers: { 'X-Owner-Token': saved.token }
        });

        if (meRes.ok) {
            const verifiedUser = await meRes.json();
            setStoredGoogleUser(verifiedUser);
        } else {
            // Re-sync the saved Google account with the backend database so they stay logged in seamlessly
            const syncRes = await fetch(`${API_BASE}/auth/google`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    email: saved.email,
                    name: saved.name,
                    picture: saved.picture || ''
                })
            });
            if (syncRes.ok) {
                const syncedUser = await syncRes.json();
                setStoredGoogleUser(syncedUser);
            }
        }
    } catch (e) {
        // Keep local Google user session active even if offline
        updateGoogleAuthHeaderUI();
    }
}

// Sign in or register via POST /api/auth/google
async function performGoogleSignIn(payload) {
    const response = await fetch(`${API_BASE}/auth/google`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
    });

    if (!response.ok) {
        throw new Error(
            await getApiError(response, 'Could not sign in with Google.')
        );
    }

    const user = await response.json();
    setStoredGoogleUser(user);
    await loadBackendReports();

    $('#google-dialog')?.close();
    toast(`Signed in with Google as ${user.name}`);

    // If the user clicked "Report an item" before signing in, open the report form now
    if (pendingReportTypeAfterLogin !== null && $('#report-dialog')) {
        const typeToOpen = pendingReportTypeAfterLogin;
        pendingReportTypeAfterLogin = null;
        openReportModal(typeToOpen);
    }
}

function openGoogleDialog() {
    const dialog = $('#google-dialog');
    if (!dialog) return;

    const loginForm = $('#google-login-form');
    const activeProfile = $('#google-active-profile');
    const savedAccountBox = $('#google-saved-account');
    const errorEl = $('#google-error');
    if (errorEl) errorEl.textContent = '';

    if (currentGoogleUser) {
        // Show currently logged-in Google account profile
        if (loginForm) loginForm.hidden = true;
        if (savedAccountBox) savedAccountBox.hidden = true;
        if (activeProfile) {
            activeProfile.hidden = false;
            $('#active-google-avatar').textContent = getInitial(currentGoogleUser.name, currentGoogleUser.email);
            $('#active-google-name').textContent = currentGoogleUser.name;
            $('#active-google-email').textContent = currentGoogleUser.email;
        }
    } else {
        // Show sign-in form + 1-click saved Google account chooser if available
        if (activeProfile) activeProfile.hidden = true;
        if (loginForm) loginForm.hidden = false;

        const lastAccount = getLastGoogleAccount();
        if (lastAccount && savedAccountBox) {
            savedAccountBox.hidden = false;
            savedAccountBox.innerHTML = `
                <button class="google-account-card" type="button" id="continue-last-google-btn">
                    <div class="google-avatar-circle">${esc(getInitial(lastAccount.name, lastAccount.email))}</div>
                    <div class="google-account-details">
                        <strong>Continue as ${esc(lastAccount.name)}</strong>
                        <small>${esc(lastAccount.email)}</small>
                    </div>
                </button>
            `;
            $('#google-email-input').value = lastAccount.email;
            $('#google-name-input').value = lastAccount.name;
        } else if (savedAccountBox) {
            savedAccountBox.hidden = true;
        }
    }

    openDialog(dialog);
}

$('#google-auth-btn')?.addEventListener('click', () => {
    pendingReportTypeAfterLogin = null;
    openGoogleDialog();
});

$('#google-saved-account')?.addEventListener('click', async (event) => {
    if (event.target.closest('#continue-last-google-btn')) {
        const lastAccount = getLastGoogleAccount();
        if (!lastAccount) return;
        try {
            await performGoogleSignIn({
                email: lastAccount.email,
                name: lastAccount.name
            });
        } catch (err) {
            if ($('#google-error')) $('#google-error').textContent = err.message;
        }
    }
});

$('#google-login-form')?.addEventListener('submit', async (event) => {
    event.preventDefault();
    const emailInput = $('#google-email-input');
    const nameInput = $('#google-name-input');
    const errorEl = $('#google-error');

    const email = (emailInput?.value || '').trim();
    const name = (nameInput?.value || '').trim();

    if (!email || !email.includes('@')) {
        if (errorEl) errorEl.textContent = 'Please enter a valid Google email address.';
        return;
    }
    if (!name) {
        if (errorEl) errorEl.textContent = 'Please enter your Google account full name.';
        return;
    }

    try {
        await performGoogleSignIn({ email, name });
    } catch (err) {
        if (errorEl) errorEl.textContent = err.message || 'Could not sign in.';
    }
});

$('#google-switch-btn')?.addEventListener('click', () => {
    if ($('#google-active-profile')) $('#google-active-profile').hidden = true;
    if ($('#google-saved-account')) $('#google-saved-account').hidden = true;
    if ($('#google-login-form')) {
        $('#google-login-form').hidden = false;
        $('#google-email-input').value = '';
        $('#google-name-input').value = '';
        $('#google-email-input').focus();
    }
});

$('#google-logout-btn')?.addEventListener('click', async () => {
    setStoredGoogleUser(null);
    $('#google-dialog')?.close();
    await loadBackendReports();
    toast('Signed out of your Google account.');
});

// Optional Google Identity Services initialization if a Google Cloud Client ID is configured
async function initGoogleIdentityServicesIfConfigured() {
    try {
        const res = await fetch(`${API_BASE}/auth/config`);
        if (!res.ok) return;
        const cfg = await res.json();
        if (cfg.googleClientId && window.google?.accounts?.id) {
            window.google.accounts.id.initialize({
                client_id: cfg.googleClientId,
                callback: async (response) => {
                    if (response.credential) {
                        await performGoogleSignIn({ credential: response.credential });
                    }
                }
            });
            const container = $('#google-gsi-button-container');
            if (container) {
                container.hidden = false;
                window.google.accounts.id.renderButton(container, {
                    theme: 'outline',
                    size: 'large',
                    width: '100%'
                });
            }
        }
    } catch (e) {
        // Built-in Google Account dialog remains available
    }
}

const today = () => {
    const date = new Date();
    return [
        date.getFullYear(),
        String(date.getMonth() + 1).padStart(2, '0'),
        String(date.getDate()).padStart(2, '0')
    ].join('-');
};

const esc = (value) => {
    return String(value ?? '').replace(/[&<>"']/g, (character) => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
    }[character]));
};

// Infer custom SVG illustration and warm pastel card background for items without a photo
function inferArtAndColor(title = '', category = '') {
    const text = `${title} ${category}`.toLowerCase();

    if (text.includes('wallet') || text.includes('purse') || text.includes('cardholder') || text.includes('id')) {
        return { art: 'wallet', color: '#e9d6bd' };
    }
    if (text.includes('tumbler') || text.includes('bottle') || text.includes('flask') || text.includes('cup') || text.includes('mug')) {
        return { art: 'bottle', color: '#dce6ce' };
    }
    if (text.includes('headphone') || text.includes('earbud') || text.includes('airpod') || text.includes('earphone') || text.includes('laptop') || text.includes('phone') || text.includes('charger') || category === 'Electronics') {
        return { art: 'headphones', color: '#e0e1dc' };
    }
    if (text.includes('notebook') || text.includes('book') || text.includes('binder') || text.includes('pen') || text.includes('calculator') || category === 'School essentials') {
        return { art: 'notebook', color: '#dbe4e9' };
    }
    if (text.includes('key') || text.includes('lanyard') || text.includes('strap') || text.includes('umbrella') || text.includes('watch') || text.includes('glasses')) {
        return { art: 'keys', color: '#e8e4d2' };
    }
    if (text.includes('bag') || text.includes('tote') || text.includes('backpack') || text.includes('pouch') || text.includes('jacket') || text.includes('hoodie') || category === 'Clothing') {
        return { art: 'bag', color: '#e4dacc' };
    }

    return { art: 'other', color: '#e6ebdf' };
}

const art = (kind) => {
    const shapes = {
        wallet: `
            <g transform="rotate(-12 120 90)">
                <rect x="48" y="48" width="145" height="95" rx="10" fill="#925938" />
                <rect x="54" y="54" width="133" height="83" rx="7" fill="none" stroke="#c98f64" stroke-dasharray="3 3" />
                <rect x="155" y="80" width="45" height="30" rx="5" fill="#ab704a" />
                <circle cx="172" cy="95" r="4" fill="#dcbf83" />
            </g>
        `,
        bottle: `
            <g transform="rotate(12 120 90)">
                <rect x="90" y="30" width="65" height="130" rx="17" fill="#8ba481" />
                <path d="M101 45V143" stroke="#bacbad" stroke-width="9" opacity=".6" />
                <rect x="98" y="18" width="49" height="23" rx="5" fill="#49664c" />
                <text x="102" y="99" fill="#eff2e4" font-size="10" font-family="Arial">DAILY</text>
            </g>
        `,
        headphones: `
            <path d="M67 105V83a53 53 0 0 1 106 0v22" fill="none" stroke="#343d38" stroke-width="18" />
            <path d="M67 83a53 53 0 0 1 106 0" fill="none" stroke="#657069" stroke-width="6" />
            <rect x="51" y="92" width="35" height="65" rx="14" fill="#414b45" />
            <rect x="154" y="92" width="35" height="65" rx="14" fill="#414b45" />
            <rect x="74" y="97" width="13" height="55" rx="6" fill="#252d28" />
            <rect x="153" y="97" width="13" height="55" rx="6" fill="#252d28" />
        `,
        notebook: `
            <g transform="rotate(-12 120 90)">
                <rect x="68" y="25" width="105" height="140" rx="5" fill="#71919d" />
                <rect x="78" y="25" width="6" height="140" fill="#426874" />
                <path d="M92 64h65M92 77h65M92 90h65M92 103h48" stroke="#bed0cf" stroke-width="2" />
                <path d="M60 45h18M60 65h18M60 85h18M60 105h18M60 125h18M60 145h18" stroke="#dae1da" stroke-width="5" />
            </g>
        `,
        keys: `
            <g transform="rotate(22 120 90)">
                <rect x="95" y="15" width="28" height="70" rx="8" fill="#6d8861" />
                <circle cx="109" cy="90" r="22" fill="none" stroke="#a3aaa0" stroke-width="6" />
                <path d="M105 110v56h15v-12h12v-13h-12v-31" fill="#b7ac7e" />
                <path d="M93 111l-22 40 12 9 8-11 10 4 6-10-10-6 11-21" fill="#a3aaa0" />
            </g>
        `,
        bag: `
            <path d="M88 64V45a32 32 0 0 1 64 0v19" fill="none" stroke="#b9a986" stroke-width="9" />
            <path d="M58 62h125l-9 105H67z" fill="#d0bc92" />
            <path d="M75 65l4 91h83l5-91" fill="none" stroke="#bfa67b" stroke-width="2" />
            <text x="89" y="120" fill="#718361" font-size="15" font-family="Georgia">good day.</text>
        `,
        other: `
            <rect x="65" y="45" width="110" height="110" rx="16" fill="#9caf8b" />
            <path d="M120 76v48M96 100h48" stroke="#f4f6ed" stroke-width="8" />
        `
    };

    return `<svg viewBox="0 0 240 190" aria-hidden="true">
        ${shapes[kind] || shapes.other}
    </svg>`;
};

function formatDate(value) {
    if (!value) {
        return '';
    }
    return new Date(value + 'T12:00:00').toLocaleDateString(undefined, {
        month: 'short',
        day: 'numeric',
        year: 'numeric'
    });
}

function visual(item) {
    const typeLabel = item.reportType === 'Found' ? '↗ FOUND' : '⌕ LOST';
    const typeClass = item.reportType === 'Found' ? 'found' : 'lost';

    let statusBadge = '';
    if (item.status === 'RESOLVED') {
        statusBadge = `<span class="status resolved">✓ RETURNED</span>`;
    } else if (item.status === 'CLAIMED') {
        statusBadge = `<span class="status claimed">CLAIMED</span>`;
    }

    const background = item.color || '#e6ebdf';
    const fallbackSvg = art(item.art);

    const itemImage = item.photo
        ? `<img src="${esc(item.photo)}" alt="${esc(item.title)}" loading="lazy" onerror="this.remove()">`
        : fallbackSvg;

    const mineBadge = item.ownedByMe
        ? `<span class="sample-label">YOUR POST</span>`
        : '';

    return `
        <div class="item-art" style="background: ${background}">
            <div class="item-badges">
                <span class="status ${typeClass}">${typeLabel}</span>
                ${statusBadge}
            </div>
            ${itemImage}
            ${mineBadge}
        </div>
    `;
}

// Normalize a backend Item JSON object into our frontend report structure
function mapBackendItem(item) {
    const rawStatus = (item.status || 'OPEN').toUpperCase();
    const isResolved = rawStatus === 'CLAIMED' || rawStatus === 'RESOLVED';
    const reportType = item.type === 'Found' ? 'Found' : 'Lost';
    const imagePath = item.imagePath || '';

    const photoUrl = imagePath
        ? (imagePath.startsWith('http')
            ? imagePath
            : `${API_SERVER}${imagePath.startsWith('/') ? '' : '/'}${imagePath}`)
        : '';

    const inferred = inferArtAndColor(item.itemName, item.category);

    return {
        id: String(item.itemId),
        title: item.itemName || 'Untitled item',
        reportType: reportType,
        type: isResolved ? 'Resolved' : reportType,
        originalType: reportType,
        status: rawStatus,
        category: item.category || 'Other',
        location: item.location || 'Campus',
        date: item.dateReported || today(),
        description: item.description || '',
        contact: item.contact || 'Ask at the campus lost-and-found desk.',
        reporterName: item.reporterName || 'Campus Member',
        ownedByMe: Boolean(item.ownedByMe),
        photo: photoUrl,
        imagePath: imagePath,
        art: inferred.art,
        color: inferred.color,
        sample: false
    };
}

let reports = [];
let backendAvailable = false;
let backendErrorMessage = '';
let loading = true;

let filter = 'All';
let mine = false;
let currentId = null;

let toastTimer;
function toast(message) {
    const toastEl = $('#toast');
    if (!toastEl) {
        return;
    }
    toastEl.textContent = message;
    toastEl.classList.add('show');

    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
        toastEl.classList.remove('show');
    }, 4000);
}

// Load reports from the Spring Boot backend with the user's Google session token
async function loadBackendReports() {
    loading = true;
    renderBoard();
    renderHomepagePreview();

    try {
        const response = await fetch(`${API_BASE}/items`, {
            headers: {
                'X-Owner-Token': getOwnerToken()
            }
        });

        if (!response.ok) {
            throw new Error(
                await getApiError(
                    response,
                    `Could not load reports (HTTP ${response.status}).`
                )
            );
        }

        const data = await response.json();
        reports = Array.isArray(data) ? data.map(mapBackendItem) : [];

        backendAvailable = true;
        backendErrorMessage = '';
        loading = false;

        renderBoard();
        renderHomepagePreview();

    } catch (error) {
        console.error('Could not load reports:', error);
        backendAvailable = false;
        backendErrorMessage = 'Could not connect to the Campus LostLink backend server.';
        loading = false;

        renderBoard();
        renderHomepagePreview();
        toast(backendErrorMessage);
    }
}

// Render the 3 most recent reports on index.html
function renderHomepagePreview() {
    const homeItemsEl = $('#home-items');
    const homeEmptyEl = $('#home-empty');

    if (!homeItemsEl) {
        return;
    }

    if (loading) {
        homeItemsEl.innerHTML = `
            <div style="grid-column: 1 / -1; text-align: center; padding: 45px 20px; color: var(--muted);">
                <p style="font-size: 13px;">Loading recent campus reports from database...</p>
            </div>
        `;
        if (homeEmptyEl) homeEmptyEl.hidden = true;
        return;
    }

    if (!backendAvailable) {
        homeItemsEl.innerHTML = `
            <div class="empty" style="grid-column: 1 / -1;">
                <span>&telrec;</span>
                <h3>Backend connection unavailable</h3>
                <p>${esc(backendErrorMessage)}</p>
                <a class="button" href="board.html">Go to Noticeboard &nearrow;</a>
            </div>
        `;
        if (homeEmptyEl) homeEmptyEl.hidden = true;
        return;
    }

    const recentList = reports.slice(0, 3);

    if (recentList.length === 0) {
        homeItemsEl.innerHTML = '';
        if (homeEmptyEl) homeEmptyEl.hidden = false;
        return;
    }

    if (homeEmptyEl) homeEmptyEl.hidden = true;

    homeItemsEl.innerHTML = recentList.map((item, index) => `
        <a
            class="item"
            href="board.html?item=${esc(item.id)}"
            style="animation-delay: ${Math.min(index * 45, 200)}ms"
            aria-label="View ${esc(item.title)}"
        >
            <div>${visual(item)}</div>
            <div class="item-copy">
                <h3>${esc(item.title)}</h3>
                <p class="item-location">↳ ${esc(item.location)}</p>
                <p class="item-author">Posted by ${esc(item.reporterName)}</p>
                <p class="item-snippet">${esc(item.description)}</p>
                <div class="item-bottom">
                    <span>${esc(formatDate(item.date))}</span>
                    <span>${esc(item.category)} <b>↗</b></span>
                </div>
            </div>
        </a>
    `).join('');
}

// Render the full noticeboard on board.html
function renderBoard() {
    const itemsContainer = $('#items');
    if (!itemsContainer) {
        return;
    }

    const query = ($('#search')?.value || '').trim().toLowerCase();
    const category = $('#category')?.value || 'All';
    const sortOrder = $('#sort')?.value || 'newest';

    if (loading) {
        itemsContainer.innerHTML = `
            <div style="grid-column: 1 / -1; text-align: center; padding: 60px 20px; color: var(--muted);">
                <p style="font-size: 13px;">Loading campus reports from the database...</p>
            </div>
        `;
        $('#empty').hidden = true;
        return;
    }

    let list = reports.filter((item) => {
        const isMine = !mine || item.ownedByMe;

        let matchesStatus = true;
        if (filter === 'Lost') {
            matchesStatus = item.reportType === 'Lost' && item.type !== 'Resolved';
        } else if (filter === 'Found') {
            matchesStatus = item.reportType === 'Found' && item.type !== 'Resolved';
        } else if (filter === 'Resolved') {
            matchesStatus = item.type === 'Resolved';
        }

        const matchesCategory = category === 'All' || item.category === category;

        const matchesSearch = !query || [
            item.title,
            item.location,
            item.description,
            item.category,
            item.reportType,
            item.reporterName
        ].some((value) => String(value || '').toLowerCase().includes(query));

        return isMine && matchesStatus && matchesCategory && matchesSearch;
    });

    list.sort((a, b) => {
        const cmp = sortOrder === 'oldest'
            ? a.date.localeCompare(b.date)
            : b.date.localeCompare(a.date);
        if (cmp !== 0) return cmp;
        return sortOrder === 'oldest'
            ? Number(a.id) - Number(b.id)
            : Number(b.id) - Number(a.id);
    });

    itemsContainer.innerHTML = list.map((item, index) => `
        <button
            class="item"
            type="button"
            data-id="${esc(item.id)}"
            style="animation-delay: ${Math.min(index * 35, 200)}ms"
            aria-label="View ${esc(item.title)}"
        >
            <div>${visual(item)}</div>
            <div class="item-copy">
                <h3>${esc(item.title)}</h3>
                <p class="item-location">↳ ${esc(item.location)}</p>
                <p class="item-author">Posted by ${esc(item.reporterName)}</p>
                <p class="item-snippet">${esc(item.description)}</p>
                <div class="item-bottom">
                    <span>${esc(formatDate(item.date))}</span>
                    <span>${esc(item.category)} <b>↗</b></span>
                </div>
            </div>
        </button>
    `).join('');

    const emptyEl = $('#empty');
    if (emptyEl) {
        emptyEl.hidden = list.length > 0;
        const emptyTitle = $('#empty-title');
        const emptyCopy = $('#empty-copy');
        if (!backendAvailable && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'Cannot reach the database server.';
            emptyCopy.textContent = backendErrorMessage;
        } else if (mine && !currentGoogleUser && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'Sign in with Google to view your reports.';
            emptyCopy.textContent = 'Click "Sign in with Google" at the top right to see and manage the reports posted under your Google account.';
        } else if (mine && emptyTitle && emptyCopy) {
            emptyTitle.textContent = `No reports posted by ${currentGoogleUser.name} yet.`;
            emptyCopy.textContent = 'Reports you post while signed in with your Google account will appear here.';
        } else if (emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'No matching reports found.';
            emptyCopy.textContent = 'Try adjusting your search or filters, or post a new report.';
        }
    }

    const statusPrefix = mine ? 'My reports · ' : '';
    const offlineSuffix = !backendAvailable ? ' · Backend offline' : '';

    if ($('#result-count')) {
        $('#result-count').textContent = statusPrefix
            + list.length
            + ' item'
            + (list.length === 1 ? '' : 's')
            + offlineSuffix;
    }

    if ($('#my-count')) {
        $('#my-count').textContent = reports.filter((r) => r.ownedByMe).length;
    }

    if ($('#clear-filters')) {
        $('#clear-filters').hidden = !(
            mine || query || category !== 'All' || filter !== 'All'
        );
    }

    $$('[data-filter]').forEach((button) => {
        const selected = button.dataset.filter === filter;
        button.classList.toggle('active', selected);
        button.setAttribute('aria-pressed', String(selected));
    });

    if ($('#my-reports')) {
        $('#my-reports').style.fontWeight = mine ? '700' : '400';
    }
}

// Set up board filters and listeners when on board.html
$$('[data-filter]').forEach((button) => {
    button.addEventListener('click', () => {
        filter = button.dataset.filter;
        renderBoard();
    });
});

$('#search')?.addEventListener('input', renderBoard);
$('#category')?.addEventListener('change', renderBoard);
$('#sort')?.addEventListener('change', renderBoard);

function resetFilters() {
    filter = 'All';
    mine = false;
    if ($('#search')) $('#search').value = '';
    if ($('#category')) $('#category').value = 'All';
    renderBoard();
}

$('#clear-filters')?.addEventListener('click', resetFilters);

$('#my-reports')?.addEventListener('click', () => {
    const wasMine = mine;
    resetFilters();
    mine = !wasMine;
    renderBoard();

    $('#board')?.scrollIntoView({
        behavior: reduced ? 'instant' : 'smooth'
    });
});

const dialogs = $$('dialog');
let opener = null;

function openDialog(dialog) {
    if (!dialog) return;
    opener = document.activeElement;
    dialog.showModal();
    document.body.classList.add('modal-open');
}

dialogs.forEach((dialog) => {
    dialog.querySelector('[data-close]')?.addEventListener('click', () => {
        dialog.close();
    });

    dialog.addEventListener('close', () => {
        document.body.classList.remove('modal-open');
        if (opener?.isConnected) {
            opener.focus();
        }
    });

    dialog.addEventListener('click', (event) => {
        if (event.target === dialog) {
            const bounds = dialog.getBoundingClientRect();
            const clickedOutside = event.clientX < bounds.left
                || event.clientX > bounds.right
                || event.clientY < bounds.top
                || event.clientY > bounds.bottom;

            if (clickedOutside) {
                dialog.close();
            }
        }
    });
});

function possibleMatches(item) {
    if (item.type === 'Resolved') {
        return [];
    }

    const words = item.title
        .toLowerCase()
        .split(/\W+/)
        .filter((word) => word.length > 3);

    return reports
        .filter((otherItem) => {
            return otherItem.id !== item.id
                && otherItem.type !== 'Resolved'
                && otherItem.reportType !== item.reportType
                && otherItem.category === item.category;
        })
        .map((otherItem) => {
            const sharedWords = words.filter((word) =>
                otherItem.title.toLowerCase().includes(word)
            ).length;
            return { item: otherItem, score: sharedWords };
        })
        .sort((a, b) => b.score - a.score)
        .slice(0, 3)
        .map((match) => match.item);
}

function formatStatusLabel(status) {
    switch ((status || 'OPEN').toUpperCase()) {
        case 'CLAIMED':
            return 'Claimed';
        case 'RESOLVED':
            return 'Returned / Resolved';
        default:
            return 'Active (Open)';
    }
}

function showDetail(id) {
    const item = reports.find((report) => report.id === String(id));
    if (!item) {
        toast('Report not found.');
        return;
    }

    currentId = item.id;
    const matches = possibleMatches(item);

    const matchButtons = matches.length
        ? matches.map((match) => `
            <button class="match-link" type="button" data-match="${esc(match.id)}">
                ${esc(match.title)} &middot; ${esc(match.reportType)} &middot; Posted by ${esc(match.reporterName)} ↗
            </button>
        `).join('')
        : '<p>No opposite-type reports in this category yet.</p>';

    const isResolved = item.status === 'RESOLVED' || item.status === 'CLAIMED';

    // Only show status update, edit, and delete controls if the logged-in Google user posted this report
    const reportAction = item.ownedByMe
        ? `
            <div class="status-box">
                <label for="detail-status-select">Manage Your Report Status</label>
                <div class="status-controls">
                    <select id="detail-status-select" aria-label="Change report status">
                        <option value="OPEN" ${item.status === 'OPEN' ? 'selected' : ''}>Active (Open)</option>
                        <option value="CLAIMED" ${item.status === 'CLAIMED' ? 'selected' : ''}>Claimed</option>
                        <option value="RESOLVED" ${item.status === 'RESOLVED' ? 'selected' : ''}>Returned / Resolved</option>
                    </select>
                    <button class="button small" type="button" id="save-status-btn">
                        Update status
                    </button>
                </div>
            </div>
            <div class="detail-actions">
                <button class="button" type="button" id="resolve-item">
                    ${isResolved ? 'Reopen report' : 'Mark as returned ✓'}
                </button>
                <button class="outline" type="button" id="edit-item">
                    Edit report
                </button>
                <button class="button delete-btn" type="button" id="delete-item">
                    Delete report
                </button>
            </div>
        `
        : `
            <div class="author-readonly-note">
                Posted by <strong>${esc(item.reporterName)}</strong> &middot; Only the Google account that posted this report can edit or delete it.
            </div>
        `;

    const possibleConnections = !isResolved
        ? `
            <div class="matches">
                <h3>Possible connections</h3>
                <p>
                    Suggestions by category and title, not verified matches.
                    Confirm identifying details before a handover.
                </p>
                ${matchButtons}
            </div>
        `
        : '';

    $('#detail-content').innerHTML = `
        <div class="detail-art">${visual(item)}</div>
        <h2>${esc(item.title)}</h2>
        <p class="detail-meta">
            <strong>${esc(item.reportType.toUpperCase())} REPORT</strong> &middot;
            Status: <strong>${esc(formatStatusLabel(item.status))}</strong><br>
            Posted by: <strong>${esc(item.reporterName)}</strong><br>
            ${esc(item.category)} &middot; ${esc(formatDate(item.date))}<br>
            ↳ ${esc(item.location)}
        </p>
        <p class="detail-description">${esc(item.description)}</p>
        <div class="contact-box">
            <strong>HANDOVER / CONTACT INSTRUCTIONS</strong>
            ${esc(item.contact)}
        </div>
        ${reportAction}
        ${possibleConnections}
    `;

    const detailDialog = $('#detail-dialog');
    if (detailDialog && !detailDialog.open) {
        openDialog(detailDialog);
    }
}

$('#items')?.addEventListener('click', (event) => {
    const itemButton = event.target.closest('[data-id]');
    if (itemButton) {
        showDetail(itemButton.dataset.id);
    }
});

async function updateReportStatus(itemId, nextStatus) {
    try {
        const response = await fetch(
            `${API_BASE}/items/${encodeURIComponent(itemId)}/status?status=${encodeURIComponent(nextStatus)}`,
            {
                method: 'PUT',
                headers: {
                    'X-Owner-Token': getOwnerToken()
                }
            }
        );

        if (!response.ok) {
            throw new Error(
                await getApiError(response, 'Could not update the report status.')
            );
        }

        await loadBackendReports();
        showDetail(itemId);
        toast(`Status updated to ${formatStatusLabel(nextStatus)}.`);
    } catch (error) {
        console.error('Status update failed:', error);
        toast(error.message || 'Could not update the report status.');
    }
}

$('#detail-content')?.addEventListener('click', async (event) => {
    const matchButton = event.target.closest('[data-match]');
    if (matchButton) {
        showDetail(matchButton.dataset.match);
        $('#detail-dialog').scrollTop = 0;
        return;
    }

    if (event.target.closest('#save-status-btn')) {
        const selectedStatus = $('#detail-status-select')?.value;
        if (selectedStatus && currentId) {
            await updateReportStatus(currentId, selectedStatus);
        }
        return;
    }

    if (event.target.closest('#resolve-item')) {
        const item = reports.find((report) => report.id === currentId);
        if (!item) {
            toast('Report not found.');
            return;
        }
        const isResolved = item.status === 'RESOLVED' || item.status === 'CLAIMED';
        const nextStatus = isResolved ? 'OPEN' : 'RESOLVED';
        await updateReportStatus(currentId, nextStatus);
        return;
    }

    if (event.target.closest('#edit-item')) {
        const item = reports.find((report) => report.id === currentId);
        if (!item || !form) {
            toast('Report not found.');
            return;
        }
        if (!item.ownedByMe) {
            toast('You can only edit reports posted by your Google account.');
            return;
        }

        $('#detail-dialog')?.close();

        form.reset();
        photoBlob = null;
        photoPreviewUrl = '';
        photoPending = false;
        photoTask++;

        form.elements.type.value = item.reportType;
        form.elements.type.disabled = true;
        form.elements.category.value = item.category;
        if (form.elements.reporterName) {
            form.elements.reporterName.value = currentGoogleUser
                ? `${currentGoogleUser.name} (${currentGoogleUser.email})`
                : item.reporterName;
        }
        form.elements.title.value = item.title;
        form.elements.location.value = item.location;
        form.elements.date.value = item.date;
        form.elements.date.max = today();
        form.elements.description.value = item.description;
        form.elements.contact.value = item.contact;

        if (item.photo) {
            $('#photo-preview').src = item.photo;
            $('#photo-preview').hidden = false;
            if ($('#remove-photo')) $('#remove-photo').hidden = false;
        } else {
            $('#photo-preview').hidden = true;
            if ($('#remove-photo')) $('#remove-photo').hidden = true;
        }

        $('#form-error').textContent = '';

        form.dataset.editId = item.id;
        form.dataset.editImagePath = item.imagePath || '';
        form.dataset.editStatus = item.status || 'OPEN';

        if ($('#dialog-title')) $('#dialog-title').textContent = 'Update your report.';
        form.querySelector('.submit').innerHTML = 'Save changes <span>&nearrow;</span>';

        openDialog($('#report-dialog'));
        return;
    }

    if (event.target.closest('#delete-item')) {
        const item = reports.find((report) => report.id === currentId);
        if (item && !item.ownedByMe) {
            toast('You can only delete reports posted by your Google account.');
            return;
        }

        const confirmed = window.confirm(
            'Are you sure you want to permanently delete your report?'
        );
        if (!confirmed) {
            return;
        }

        try {
            const response = await fetch(
                `${API_BASE}/items/${encodeURIComponent(currentId)}`,
                {
                    method: 'DELETE',
                    headers: {
                        'X-Owner-Token': getOwnerToken()
                    }
                }
            );

            if (!response.ok) {
                throw new Error(
                    await getApiError(response, 'Could not delete the report.')
                );
            }

            await loadBackendReports();
            $('#detail-dialog')?.close();
            currentId = null;
            toast('Your report was deleted.');
        } catch (error) {
            console.error('Delete failed:', error);
            toast(error.message || 'Could not delete the report.');
        }
    }
});

const form = $('#report-form');

let photoBlob = null;
let photoPreviewUrl = '';
let photoPending = false;
let photoTask = 0;

function clearSelectedPhoto() {
    photoBlob = null;
    photoPreviewUrl = '';
    photoPending = false;
    photoTask++;
    if (form?.elements.photo) {
        form.elements.photo.value = '';
    }
    if ($('#photo-preview')) {
        $('#photo-preview').src = '';
        $('#photo-preview').hidden = true;
    }
    if ($('#remove-photo')) {
        $('#remove-photo').hidden = true;
    }
}

$('#remove-photo')?.addEventListener('click', () => {
    clearSelectedPhoto();
    if (form?.dataset.editImagePath !== undefined) {
        form.dataset.editImagePath = '';
    }
});

function openReportModal(reportType) {
    if (!form) return;

    // Require Google Sign-In before posting a report so the user's Google name is always registered
    if (!currentGoogleUser) {
        pendingReportTypeAfterLogin = reportType;
        toast('Please sign in with Google to post a report.');
        openGoogleDialog();
        return;
    }

    form.reset();
    clearSelectedPhoto();

    delete form.dataset.editId;
    delete form.dataset.editImagePath;
    delete form.dataset.editStatus;

    form.elements.type.disabled = false;
    form.elements.type.value = reportType === 'Found' ? 'Found' : 'Lost';
    if (form.elements.reporterName) {
        form.elements.reporterName.value = `${currentGoogleUser.name} (${currentGoogleUser.email})`;
    }
    form.elements.date.max = today();
    form.elements.date.value = today();

    $('#form-error').textContent = '';
    if ($('#dialog-title')) $('#dialog-title').textContent = 'Let’s get it listed.';
    form.querySelector('.submit').innerHTML = 'Post report <span>&nearrow;</span>';

    openDialog($('#report-dialog'));
}

$$('[data-report]').forEach((button) => {
    button.addEventListener('click', () => {
        const requestedType = button.dataset.report === 'Found' ? 'Found' : 'Lost';
        openReportModal(requestedType);
    });
});

// Convert a data URL directly into a Blob without calling fetch(dataUrl)
function dataUrlToBlob(dataUrl) {
    const parts = dataUrl.split(',');
    const mimeMatch = parts[0].match(/:(.*?);/);
    const mime = mimeMatch ? mimeMatch[1] : 'image/jpeg';
    const binaryString = atob(parts[1]);
    const len = binaryString.length;
    const bytes = new Uint8Array(len);
    for (let i = 0; i < len; i++) {
        bytes[i] = binaryString.charCodeAt(i);
    }
    return new Blob([bytes], { type: mime });
}

// Compress a selected photo before uploading and return { blob, previewUrl }
async function prepareImage(file) {
    return new Promise((resolve, reject) => {
        const reader = new FileReader();

        reader.onerror = () => {
            reject(new Error('The photo could not be read.'));
        };

        reader.onload = () => {
            const image = new Image();

            image.onerror = () => {
                reject(new Error('This photo could not be opened. Try another JPG, PNG, or WebP.'));
            };

            image.onload = () => {
                const scale = Math.min(1, 1200 / Math.max(image.width, image.height));
                const canvas = document.createElement('canvas');
                canvas.width = Math.max(1, Math.round(image.width * scale));
                canvas.height = Math.max(1, Math.round(image.height * scale));

                const context = canvas.getContext('2d');
                if (!context) {
                    resolve({ blob: file, previewUrl: reader.result });
                    return;
                }

                context.fillStyle = '#f7f7f0';
                context.fillRect(0, 0, canvas.width, canvas.height);
                context.drawImage(image, 0, 0, canvas.width, canvas.height);

                const previewUrl = canvas.toDataURL('image/jpeg', 0.85);

                if (typeof canvas.toBlob === 'function') {
                    canvas.toBlob(
                        (blob) => {
                            if (blob) {
                                resolve({ blob, previewUrl });
                            } else {
                                resolve({ blob: dataUrlToBlob(previewUrl), previewUrl });
                            }
                        },
                        'image/jpeg',
                        0.85
                    );
                } else {
                    resolve({ blob: dataUrlToBlob(previewUrl), previewUrl });
                }
            };

            image.src = reader.result;
        };

        reader.readAsDataURL(file);
    });
}

form?.elements.photo?.addEventListener('change', async () => {
    const task = ++photoTask;

    photoBlob = null;
    photoPreviewUrl = '';
    $('#photo-preview').hidden = true;
    if ($('#remove-photo')) $('#remove-photo').hidden = true;
    $('#form-error').textContent = '';

    const file = form.elements.photo.files[0];
    photoPending = false;

    if (!file) {
        return;
    }

    const allowedTypes = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp'];
    const fileName = (file.name || '').toLowerCase();
    const hasValidExtension = ['.jpg', '.jpeg', '.png', '.webp'].some((ext) => fileName.endsWith(ext));
    const maximumSize = 5 * 1024 * 1024;

    if ((!allowedTypes.includes(file.type) && !hasValidExtension) || file.size > maximumSize) {
        $('#form-error').textContent = 'Choose a JPG, PNG, or WebP photo under 5 MB.';
        form.elements.photo.value = '';
        return;
    }

    photoPending = true;

    try {
        const prepared = await prepareImage(file);
        if (task !== photoTask) {
            return;
        }

        photoBlob = prepared.blob;
        photoPreviewUrl = prepared.previewUrl;

        $('#photo-preview').src = photoPreviewUrl;
        $('#photo-preview').hidden = false;
        if ($('#remove-photo')) $('#remove-photo').hidden = false;

    } catch (error) {
        if (task === photoTask) {
            $('#form-error').textContent = error.message;
            form.elements.photo.value = '';
        }
    } finally {
        if (task === photoTask) {
            photoPending = false;
        }
    }
});

// Upload the prepared photo Blob directly to Spring Boot via FormData
async function uploadPhotoBlob(blob) {
    const uploadForm = new FormData();
    uploadForm.append('file', blob, 'item-photo.jpg');

    const uploadResponse = await fetch(`${API_BASE}/photos`, {
        method: 'POST',
        headers: {
            'X-Owner-Token': getOwnerToken()
        },
        body: uploadForm
    });

    if (!uploadResponse.ok) {
        throw new Error(
            await getApiError(uploadResponse, 'The photo could not be uploaded.')
        );
    }

    const uploadResult = await uploadResponse.json();
    if (!uploadResult.imagePath) {
        throw new Error('The backend did not return an image path.');
    }

    return uploadResult.imagePath;
}

form?.addEventListener('submit', async (event) => {
    event.preventDefault();

    if (!currentGoogleUser) {
        $('#form-error').textContent = 'Please sign in with your Google account first.';
        openGoogleDialog();
        return;
    }

    if (photoPending) {
        $('#form-error').textContent =
            'Your photo is still being prepared. Please try again in a moment.';
        return;
    }

    const requiredFields = ['title', 'location', 'description', 'contact'];
    const hasEmptyField = requiredFields.some((fieldName) => {
        return !form.elements[fieldName]?.value.trim();
    });

    if (hasEmptyField) {
        $('#form-error').textContent =
            'Please complete all required fields.';
        return;
    }

    const date = form.elements.date.value;
    if (!date || date > today()) {
        $('#form-error').textContent = 'Choose today or an earlier date.';
        return;
    }

    const reporterName = currentGoogleUser.name;
    const type = form.elements.type.value;
    const isEditing = Boolean(form.dataset.editId);
    const editId = form.dataset.editId;
    const ownerToken = getOwnerToken();

    const submitBtn = form.querySelector('.submit');
    submitBtn.disabled = true;
    const originalBtnText = submitBtn.innerHTML;
    submitBtn.innerHTML = isEditing ? 'Saving changes...' : 'Posting report...';
    $('#form-error').textContent = '';

    try {
        let imagePath = isEditing ? (form.dataset.editImagePath || '') : '';

        if (photoBlob) {
            imagePath = await uploadPhotoBlob(photoBlob);
        }

        const itemData = {
            type: type,
            itemName: form.elements.title.value.trim(),
            category: form.elements.category.value,
            description: form.elements.description.value.trim(),
            location: form.elements.location.value.trim(),
            dateReported: date,
            status: isEditing ? (form.dataset.editStatus || 'OPEN') : 'OPEN',
            imagePath: imagePath,
            contact: form.elements.contact.value.trim(),
            reporterName: reporterName,
            ownerToken: ownerToken
        };

        let response;
        if (isEditing) {
            response = await fetch(`${API_BASE}/items/${encodeURIComponent(editId)}`, {
                method: 'PUT',
                headers: {
                    'Content-Type': 'application/json',
                    'X-Owner-Token': ownerToken
                },
                body: JSON.stringify(itemData)
            });
        } else {
            const endpoint = type === 'Found' ? '/items/found' : '/items/lost';
            response = await fetch(`${API_BASE}${endpoint}`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    'X-Owner-Token': ownerToken
                },
                body: JSON.stringify(itemData)
            });
        }

        if (!response.ok) {
            throw new Error(
                await getApiError(
                    response,
                    isEditing ? 'Could not update the report.' : 'Could not submit the report.'
                )
            );
        }

        await response.json();
        await loadBackendReports();

        $('#report-dialog')?.close();

        delete form.dataset.editId;
        delete form.dataset.editImagePath;
        delete form.dataset.editStatus;
        form.elements.type.disabled = false;

        resetFilters();

        $('#board')?.scrollIntoView({
            behavior: reduced ? 'instant' : 'smooth'
        });

        toast(
            isEditing
                ? 'Your report was updated!'
                : `Report posted as ${reporterName}!`
        );

    } catch (error) {
        console.error('Report submission failed:', error);
        const friendlyMessage = error.message === 'Failed to fetch'
            ? 'Could not reach the backend server. Please make sure the server is running.'
            : (error.message || 'Could not submit the report.');
        $('#form-error').textContent = friendlyMessage;
    } finally {
        submitBtn.disabled = false;
        submitBtn.innerHTML = originalBtnText;
    }
});

// Motion / Accessibility toggle
const preference = matchMedia('(prefers-reduced-motion: reduce)');
let reduced = preference.matches;

function setMotion(value) {
    reduced = value;
    document.documentElement.classList.toggle('no-motion', reduced);

    const motionBtn = $('#motion');
    if (motionBtn) {
        motionBtn.textContent = reduced ? 'Motion: off' : 'Motion: on';
        motionBtn.setAttribute('aria-pressed', String(reduced));
    }
}

setMotion(reduced);

$('#motion')?.addEventListener('click', () => {
    setMotion(!reduced);
});

preference.addEventListener('change', (event) => {
    setMotion(event.matches);
});

if ('IntersectionObserver' in window) {
    const observer = new IntersectionObserver((entries) => {
        entries.forEach((entry) => {
            if (entry.isIntersecting) {
                entry.target.classList.add('visible');
                observer.unobserve(entry.target);
            }
        });
    }, { threshold: 0.1 });

    $$('.reveal').forEach((element) => {
        observer.observe(element);
    });
} else {
    $$('.reveal').forEach((element) => {
        element.classList.add('visible');
    });
}

let queued = false;
window.addEventListener('scroll', () => {
    if (queued || reduced) {
        return;
    }
    queued = true;
    requestAnimationFrame(() => {
        document.documentElement.style.setProperty(
            '--parallax',
            Math.min(window.scrollY * 0.08, 40) + 'px'
        );
        queued = false;
    });
}, { passive: true });

// Handle URL query parameters on board.html (?report=lost, ?report=found, ?view=mine, ?item=ID)
async function initializePage() {
    await restoreGoogleSession();
    initGoogleIdentityServicesIfConfigured();
    renderBoard();
    renderHomepagePreview();
    await loadBackendReports();

    const params = new URLSearchParams(window.location.search);
    const requestedReport = params.get('report');
    const requestedView = params.get('view');
    const requestedItem = params.get('item');

    if (requestedReport === 'found') {
        openReportModal('Found');
    } else if (requestedReport === 'lost') {
        openReportModal('Lost');
    }

    if (requestedView === 'mine') {
        mine = true;
        renderBoard();
    }

    if (requestedItem) {
        showDetail(requestedItem);
    }
}

initializePage();
