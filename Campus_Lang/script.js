'use strict';

document.documentElement.classList.add('js');

const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];

// Automatically use same-origin relative URLs (/api and /uploads) when served by
// Spring Boot (:8080), a public tunnel, or cloud hosting.
// Only fall back to http://localhost:8080 when opened via Live Server (:5500/:5501) or file://
const isSeparateDevServer =
    window.location.protocol === 'file:' ||
    window.location.port === '5500' ||
    window.location.port === '5501';
const API_SERVER = isSeparateDevServer ? 'http://localhost:8080' : '';
const API_BASE = `${API_SERVER}/api`;

// Private Report Owner Keys (stored silently per report ID in localStorage and verified with backend)
const OWNER_KEYS_STORAGE_KEY = 'campus-lostlink-owner-keys';
const OWNER_TOKEN_HEADER = 'X-Report-Owner-Token';
const verifiedOwnedReportIds = new Set();

function getOwnerKeyMap() {
    try {
        const raw = localStorage.getItem(OWNER_KEYS_STORAGE_KEY);
        if (!raw) return {};
        const parsed = JSON.parse(raw);
        return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {};
    } catch (e) {
        return {};
    }
}

function getReportOwnerKey(reportId) {
    if (reportId === undefined || reportId === null) return '';
    const idKey = String(reportId).trim();
    if (!idKey) return '';
    const map = getOwnerKeyMap();
    const token = map[idKey];
    return typeof token === 'string' ? token.trim() : '';
}

function saveReportOwnerKey(reportId, ownerToken) {
    if (reportId === undefined || reportId === null || !ownerToken || typeof ownerToken !== 'string') return;
    const idKey = String(reportId).trim();
    const cleanToken = ownerToken.trim();
    if (!idKey || !cleanToken) return;
    try {
        const map = getOwnerKeyMap();
        map[idKey] = cleanToken;
        localStorage.setItem(OWNER_KEYS_STORAGE_KEY, JSON.stringify(map));
        verifiedOwnedReportIds.add(idKey);
    } catch (e) {
        console.error('Could not save report owner key to localStorage:', e);
    }
}

function removeReportOwnerKey(reportId) {
    if (reportId === undefined || reportId === null) return;
    const idKey = String(reportId).trim();
    verifiedOwnedReportIds.delete(idKey);
    try {
        const map = getOwnerKeyMap();
        delete map[idKey];
        localStorage.setItem(OWNER_KEYS_STORAGE_KEY, JSON.stringify(map));
    } catch (e) {
        console.error('Could not remove report owner key from localStorage:', e);
    }
}

// Determines whether the current browser owns a specific report ID.
// Requires both a saved private key for that exact report ID AND backend verification.
function isReportOwner(reportId) {
    if (reportId === undefined || reportId === null) return false;
    const idKey = String(reportId).trim();
    if (!idKey) return false;
    const localKey = getReportOwnerKey(idKey);
    if (!localKey) {
        verifiedOwnedReportIds.delete(idKey);
        return false;
    }
    return verifiedOwnedReportIds.has(idKey);
}

// Silently verify any locally stored report owner keys against the backend SHA-256 hash
async function verifyStoredOwnerKeysWithBackend(reportList) {
    const itemsToCheck = Array.isArray(reportList) ? reportList : [];
    const activeIds = new Set(itemsToCheck.map((item) => String(item.id)));

    // Clear verified status for reports no longer in the list
    for (const verifiedId of [...verifiedOwnedReportIds]) {
        if (!activeIds.has(verifiedId) || !getReportOwnerKey(verifiedId)) {
            verifiedOwnedReportIds.delete(verifiedId);
        }
    }

    const checks = itemsToCheck.map(async (item) => {
        const reportId = String(item.id);
        const candidateKey = getReportOwnerKey(reportId);
        if (!candidateKey) {
            verifiedOwnedReportIds.delete(reportId);
            return;
        }

        try {
            const response = await fetch(
                `${API_BASE}/items/${encodeURIComponent(reportId)}/verify-owner`,
                {
                    method: 'POST',
                    headers: {
                        [OWNER_TOKEN_HEADER]: candidateKey
                    }
                }
            );
            if (response.ok) {
                verifiedOwnedReportIds.add(reportId);
            } else {
                verifiedOwnedReportIds.delete(reportId);
                if (response.status === 403 || response.status === 404) {
                    removeReportOwnerKey(reportId);
                }
            }
        } catch (e) {
            // Keep existing verification state if network check fails transiently
        }
    });

    await Promise.all(checks);
}

// Ensure the visible "Your name" field is always present right after "Handover or contact instructions"
// and before the photo upload section, even if a browser cached an older HTML structure.
function ensureYourNameFieldInForm() {
    const reportForm = $('#report-form');
    if (!reportForm) return;

    if (!reportForm.querySelector('input[name="postedBy"]')) {
        const label = document.createElement('label');
        label.id = 'your-name-field-label';
        label.innerHTML = `
            Your name
            <input id="your-name-input" maxlength="150" name="postedBy" placeholder="Enter your full name" required type="text" />
            <small class="field-helper">Your name will appear on this report so others can identify and contact you.</small>
        `;
        const uploadWrapper = reportForm.querySelector('.upload-wrapper') || reportForm.querySelector('.upload');
        if (uploadWrapper) {
            reportForm.insertBefore(label, uploadWrapper);
        } else {
            reportForm.appendChild(label);
        }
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

// Always compute today's date in Asia/Manila (YYYY-MM-DD) to match backend date validation
const today = () => {
    try {
        const parts = new Intl.DateTimeFormat('en-CA', {
            timeZone: 'Asia/Manila',
            year: 'numeric',
            month: '2-digit',
            day: '2-digit'
        }).formatToParts(new Date());
        const year = parts.find((p) => p.type === 'year')?.value;
        const month = parts.find((p) => p.type === 'month')?.value;
        const day = parts.find((p) => p.type === 'day')?.value;
        if (year && month && day) {
            return `${year}-${month}-${day}`;
        }
    } catch (e) {
        // Fallback to local system date if Intl timeZone is unavailable
    }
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
        statusBadge = `<span class="status claimed">✓ CLAIMED</span>`;
    }

    const background = item.color || '#e6ebdf';
    const fallbackSvg = art(item.art);

    const itemImage = item.photo
        ? `
            <img
                class="zoomable-photo"
                src="${esc(item.photo)}"
                data-full-src="${esc(item.photo)}"
                data-caption="${esc(item.title)} (${esc(item.reportType)} report)"
                alt="${esc(item.title)}"
                title="Click to view full-size photo"
                loading="lazy"
                onerror="this.hidden=true; this.classList.remove('zoomable-photo'); if(this.nextElementSibling) this.nextElementSibling.hidden=false; if(this.parentElement.querySelector('.photo-zoom-hint')) this.parentElement.querySelector('.photo-zoom-hint').hidden=true;"
            >
            <div class="photo-fallback-art" hidden>${fallbackSvg}</div>
            <span class="photo-zoom-hint" aria-hidden="true">⤢ Click photo to enlarge</span>
        `
        : fallbackSvg;

    return `
        <div class="item-art" style="background: ${background}">
            <div class="item-badges">
                <span class="status ${typeClass}">${typeLabel}</span>
                ${statusBadge}
            </div>
            ${itemImage}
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
    const authorName = (item.postedBy && item.postedBy.trim())
        ? item.postedBy.trim()
        : 'Campus Student';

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
        postedBy: authorName,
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

// Load reports from the Spring Boot backend
async function loadBackendReports() {
    loading = true;
    renderBoard();
    renderHomepagePreview();

    try {
        const response = await fetch(`${API_BASE}/items`);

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
        await verifyStoredOwnerKeysWithBackend(reports);

        backendAvailable = true;
        backendErrorMessage = '';
        loading = false;

        renderBoard();
        renderHomepagePreview();

    } catch (error) {
        console.error('Could not load reports:', error);
        backendAvailable = false;
        backendErrorMessage = 'Could not connect to the Campus LostLink backend server (http://localhost:8080).';
        loading = false;

        renderBoard();
        renderHomepagePreview();
        toast(backendErrorMessage);
    }
}

// Ensure live report counters and "Returned / Claimed" tab label are present in the DOM
function ensureReportCountersAndTabs() {
    const resolvedTab = document.querySelector('[data-filter="Resolved"]');
    if (resolvedTab) {
        resolvedTab.textContent = 'Returned / Claimed';
    }

    const boardTools = $('#board .board-tools');
    if (boardTools && !$('#board-stats')) {
        const statsEl = document.createElement('div');
        statsEl.id = 'board-stats';
        statsEl.className = 'report-stats';
        statsEl.setAttribute('aria-label', 'Live report statistics');
        statsEl.innerHTML = `
            <div class="stat-card">
                <span class="stat-label">TOTAL REPORTS</span>
                <strong class="stat-value" data-stat="total" id="stat-total">0</strong>
                <small class="stat-note">All active &amp; completed reports in database</small>
            </div>
            <div class="stat-card stat-lost">
                <span class="stat-label">LOST REPORTS</span>
                <strong class="stat-value" data-stat="lost" id="stat-lost">0</strong>
                <small class="stat-note">All active &amp; returned lost item reports</small>
            </div>
            <div class="stat-card stat-found">
                <span class="stat-label">FOUND REPORTS</span>
                <strong class="stat-value" data-stat="found" id="stat-found">0</strong>
                <small class="stat-note">All active &amp; claimed found item reports</small>
            </div>
        `;
        boardTools.parentNode.insertBefore(statsEl, boardTools);
    }

    const homeItems = $('#home-items');
    if (homeItems && !$('#home-stats')) {
        const statsEl = document.createElement('div');
        statsEl.id = 'home-stats';
        statsEl.className = 'report-stats';
        statsEl.setAttribute('aria-label', 'Live report statistics');
        statsEl.innerHTML = `
            <div class="stat-card">
                <span class="stat-label">TOTAL REPORTS</span>
                <strong class="stat-value" data-stat="total">0</strong>
                <small class="stat-note">All active &amp; completed reports in database</small>
            </div>
            <div class="stat-card stat-lost">
                <span class="stat-label">LOST REPORTS</span>
                <strong class="stat-value" data-stat="lost">0</strong>
                <small class="stat-note">All active &amp; returned lost item reports</small>
            </div>
            <div class="stat-card stat-found">
                <span class="stat-label">FOUND REPORTS</span>
                <strong class="stat-value" data-stat="found">0</strong>
                <small class="stat-note">All active &amp; claimed found item reports</small>
            </div>
        `;
        homeItems.parentNode.insertBefore(statsEl, homeItems);
    }
}

// Update TOTAL REPORTS, LOST REPORTS, and FOUND REPORTS counters from live MySQL records
function updateReportCounters() {
    ensureReportCountersAndTabs();

    const totalCount = reports.length;
    const lostCount = reports.filter((item) => item.reportType === 'Lost').length;
    const foundCount = reports.filter((item) => item.reportType === 'Found').length;

    $$('[data-stat="total"]').forEach((el) => {
        el.textContent = String(totalCount);
    });
    $$('[data-stat="lost"]').forEach((el) => {
        el.textContent = String(lostCount);
    });
    $$('[data-stat="found"]').forEach((el) => {
        el.textContent = String(foundCount);
    });
}

// Render the 3 most recent reports on index.html
function renderHomepagePreview() {
    updateReportCounters();

    const homeItemsEl = $('#home-items');
    const homeEmptyEl = $('#home-empty');

    if (!homeItemsEl) {
        return;
    }

    if (loading) {
        homeItemsEl.innerHTML = `
            <div style="grid-column: 1 / -1; text-align: center; padding: 45px 20px; color: var(--muted);">
                <p style="font-size: 13px;">Loading recent campus reports from MySQL...</p>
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

    const activeRecentList = reports
        .filter((item) => item.status === 'OPEN')
        .slice(0, 3);
    const recentList = activeRecentList.length > 0 ? activeRecentList : reports.slice(0, 3);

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
                <p class="item-author">Posted by: ${esc(item.postedBy)} &middot; Status: <strong>${esc(formatStatusLabel(item.status, item.reportType))}</strong></p>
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
    updateReportCounters();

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
                <p style="font-size: 13px;">Loading campus reports from the MySQL database...</p>
            </div>
        `;
        $('#empty').hidden = true;
        return;
    }

    let list = reports.filter((item) => {
        const isMine = !mine || isReportOwner(item.id);
        const isCompleted = item.status === 'RESOLVED' || item.status === 'CLAIMED';

        let matchesStatus = true;
        if (filter === 'All') {
            // ALL ITEMS: Active LOST and Active FOUND reports only (do NOT show Returned or Claimed)
            matchesStatus = !isCompleted;
        } else if (filter === 'Lost') {
            // LOST: Active LOST reports only
            matchesStatus = item.reportType === 'Lost' && !isCompleted;
        } else if (filter === 'Found') {
            // FOUND: Active FOUND reports only
            matchesStatus = item.reportType === 'Found' && !isCompleted;
        } else if (filter === 'Resolved') {
            // RETURNED / CLAIMED: Completed LOST (Returned) and Completed FOUND (Claimed) reports
            matchesStatus = isCompleted;
        }

        const matchesCategory = category === 'All' || item.category === category;

        const matchesSearch = !query || [
            item.title,
            item.location,
            item.description,
            item.category,
            item.reportType,
            item.postedBy,
            formatStatusLabel(item.status, item.reportType)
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
                <p class="item-author">Posted by: ${esc(item.postedBy)} &middot; Status: <strong>${esc(formatStatusLabel(item.status, item.reportType))}</strong></p>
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
        } else if (reports.length === 0 && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'No reports yet. Be the first to report a lost or found item!';
            emptyCopy.textContent = 'Submit a lost or found item report above to get it listed on the campus noticeboard.';
        } else if (mine && list.length === 0 && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'You have not posted any reports in this section yet.';
            emptyCopy.textContent = 'Reports you submit on this device will appear here.';
        } else if (filter === 'Resolved' && list.length === 0 && !query && category === 'All' && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'No returned or claimed reports yet.';
            emptyCopy.textContent = 'Completed lost and found reports will appear here once marked as Returned or Claimed.';
        } else if (filter === 'Lost' && list.length === 0 && !query && category === 'All' && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'No active lost item reports right now.';
            emptyCopy.textContent = 'Lost something on campus? Click "Report a lost item" above to post it.';
        } else if (filter === 'Found' && list.length === 0 && !query && category === 'All' && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'No active found item reports right now.';
            emptyCopy.textContent = 'Found something on campus? Click "Report a found item" above to help it find its owner.';
        } else if (filter === 'All' && list.length === 0 && !query && category === 'All' && emptyTitle && emptyCopy) {
            emptyTitle.textContent = 'No active reports right now.';
            emptyCopy.textContent = 'All submitted reports have been completed and moved to Returned / Claimed, or you can post a new report above.';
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
        const ownedCount = reports.filter((item) => isReportOwner(item.id)).length;
        $('#my-count').textContent = ownedCount;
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

const dialogs = $$('dialog:not(#image-lightbox)');
let opener = null;
let lightboxOpener = null;

function syncBodyScrollLock() {
    const anyDialogOpen = $$('dialog[open]').length > 0;
    document.body.classList.toggle('modal-open', anyDialogOpen);
}

function openDialog(dialog) {
    if (!dialog) return;
    opener = document.activeElement;
    dialog.showModal();
    syncBodyScrollLock();
}

dialogs.forEach((dialog) => {
    dialog.querySelector('[data-close]')?.addEventListener('click', () => {
        dialog.close();
    });

    dialog.addEventListener('close', () => {
        syncBodyScrollLock();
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

// ─── Full-Size Image Viewer / Lightbox ────────────────────────────

function ensureImageLightbox() {
    let lightbox = $('#image-lightbox');
    if (!lightbox) {
        lightbox = document.createElement('dialog');
        lightbox.id = 'image-lightbox';
        lightbox.className = 'image-lightbox';
        lightbox.setAttribute('aria-label', 'Full-size item photo viewer');
        lightbox.innerHTML = `
            <button aria-label="Close full-size image viewer" class="lightbox-close" id="lightbox-close" title="Close (Esc)" type="button">&times;</button>
            <div class="lightbox-stage" id="lightbox-stage">
                <img alt="" class="lightbox-img" id="lightbox-img" />
                <div class="lightbox-error" hidden id="lightbox-error">
                    <span>&telrec;</span>
                    <p>This photo could not be loaded or is currently unavailable.</p>
                </div>
                <p class="lightbox-caption" id="lightbox-caption"></p>
            </div>
        `;
        document.body.appendChild(lightbox);
    }

    if (!lightbox.dataset.bound) {
        lightbox.dataset.bound = 'true';

        const closeBtn = lightbox.querySelector('#lightbox-close');
        const imgEl = lightbox.querySelector('#lightbox-img');
        const errorEl = lightbox.querySelector('#lightbox-error');

        closeBtn?.addEventListener('click', (event) => {
            event.stopPropagation();
            closeImageLightbox();
        });

        // Handle missing or broken image inside the viewer gracefully
        imgEl?.addEventListener('error', () => {
            if (!lightbox.open) return;
            imgEl.hidden = true;
            if (errorEl) errorEl.hidden = false;
        });

        imgEl?.addEventListener('load', () => {
            imgEl.hidden = false;
            if (errorEl) errorEl.hidden = true;
        });

        // Close when clicking the dark backdrop outside the image
        lightbox.addEventListener('click', (event) => {
            if (event.target === imgEl || event.target.closest('#lightbox-close') || event.target.closest('#lightbox-error')) {
                return;
            }
            closeImageLightbox();
        });

        // Prevent Escape from bubbling to an underlying dialog (#detail-dialog)
        lightbox.addEventListener('cancel', (event) => {
            event.preventDefault();
            event.stopPropagation();
            closeImageLightbox();
        });

        lightbox.addEventListener('close', () => {
            if (imgEl) {
                imgEl.removeAttribute('src');
            }
            syncBodyScrollLock();
            if (lightboxOpener?.isConnected && typeof lightboxOpener.focus === 'function') {
                lightboxOpener.focus();
            }
            lightboxOpener = null;
        });
    }

    return lightbox;
}

function openImageLightbox(src, caption = '', triggerEl = null) {
    if (!src) return;
    const lightbox = ensureImageLightbox();
    const imgEl = lightbox.querySelector('#lightbox-img');
    const errorEl = lightbox.querySelector('#lightbox-error');
    const captionEl = lightbox.querySelector('#lightbox-caption');

    lightboxOpener = triggerEl || document.activeElement;

    if (errorEl) errorEl.hidden = true;
    if (imgEl) {
        imgEl.hidden = false;
        imgEl.alt = caption || 'Full-size item photo';
        imgEl.src = src;
    }
    if (captionEl) {
        captionEl.textContent = caption || '';
        captionEl.hidden = !caption;
    }

    if (!lightbox.open) {
        lightbox.showModal();
    }
    syncBodyScrollLock();
}

function closeImageLightbox() {
    const lightbox = $('#image-lightbox');
    if (lightbox && lightbox.open) {
        lightbox.close();
    }
    syncBodyScrollLock();
}

// Intercept clicks on any uploaded report photo (on Lost/Found cards, homepage cards, or report details)
// in the capture phase so clicking a photo opens the full-size viewer without triggering card navigation or detail modal actions.
document.addEventListener('click', (event) => {
    const photoEl = event.target.closest('img.zoomable-photo');
    if (!photoEl || photoEl.hidden) {
        return;
    }

    const fullSrc = photoEl.dataset.fullSrc || photoEl.currentSrc || photoEl.src;
    if (!fullSrc) {
        return;
    }

    event.preventDefault();
    event.stopPropagation();

    const caption = photoEl.dataset.caption || photoEl.alt || '';
    openImageLightbox(fullSrc, caption, photoEl);
}, true);

// Close lightbox on Escape key while keeping underlying dialogs open
document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
        const lightbox = $('#image-lightbox');
        if (lightbox && lightbox.open) {
            event.preventDefault();
            event.stopPropagation();
            closeImageLightbox();
        }
    }
}, true);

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

function formatStatusLabel(status, reportType = '') {
    const normalized = (status || 'OPEN').toUpperCase();
    switch (normalized) {
        case 'CLAIMED':
            return 'Claimed';
        case 'RESOLVED':
        case 'RETURNED':
            return 'Returned';
        default:
            return 'Active (Open)';
    }
}

function renderDetailModalContent(item, ownedByThisBrowser) {
    const matches = possibleMatches(item);

    const matchButtons = matches.length
        ? matches.map((match) => `
            <button class="match-link" type="button" data-match="${esc(match.id)}">
                ${esc(match.title)} &middot; ${esc(match.reportType)} &middot; Posted by: ${esc(match.postedBy)} ↗
            </button>
        `).join('')
        : '<p>No opposite-type reports in this category yet.</p>';

    const isCompleted = item.status === 'RESOLVED' || item.status === 'CLAIMED';

    // Determine the single green action button label based on report type and current status:
    // - LOST + Active (OPEN)  -> "Mark as Returned ✓"
    // - FOUND + Active (OPEN) -> "Mark as Claimed ✓"
    // - Completed report      -> "Reopen Report"
    let statusActionLabel;
    if (isCompleted) {
        statusActionLabel = 'Reopen Report';
    } else if (item.reportType === 'Found') {
        statusActionLabel = 'Mark as Claimed ✓';
    } else {
        statusActionLabel = 'Mark as Returned ✓';
    }

    // Only render the action buttons if the current browser is verified as the owner of this exact report ID.
    // The redundant "Update Report Status" dropdown and "Update status" button have been removed.
    const reportAction = ownedByThisBrowser
        ? `
            <div class="detail-actions">
                <button class="button" type="button" id="resolve-item">
                    ${statusActionLabel}
                </button>
                <button class="outline" type="button" id="edit-item">
                    Edit report
                </button>
                <button class="button delete-btn" type="button" id="delete-item">
                    Delete report
                </button>
            </div>
        `
        : '';

    const possibleConnections = !isCompleted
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

    const statusLabel = formatStatusLabel(item.status, item.reportType);

    $('#detail-content').innerHTML = `
        <div class="detail-art">${visual(item)}</div>
        <h2>${esc(item.title)}</h2>
        <p class="detail-meta">
            <strong>${esc(item.reportType.toUpperCase())} REPORT</strong> &middot;
            Report Status: <strong>${esc(statusLabel)}</strong><br>
            Category: ${esc(item.category)}<br>
            Location: ${esc(item.location)}<br>
            Date: ${esc(formatDate(item.date))}<br>
            Posted by: <strong>${esc(item.postedBy)}</strong>
        </p>
        <p class="detail-description">${esc(item.description)}</p>
        <div class="contact-box">
            <strong>HANDOVER / CONTACT INSTRUCTIONS</strong>
            ${esc(item.contact)}
        </div>
        ${reportAction}
        ${possibleConnections}
    `;
}

function showDetail(id) {
    const targetId = String(id).trim();
    const item = reports.find((report) => String(report.id) === targetId);
    if (!item) {
        toast('Report not found.');
        return;
    }

    currentId = String(item.id);

    // Recalculate ownership specifically for this report ID
    const candidateKey = getReportOwnerKey(currentId);
    const initiallyOwned = Boolean(candidateKey) && isReportOwner(currentId);

    renderDetailModalContent(item, initiallyOwned);

    const detailDialog = $('#detail-dialog');
    if (detailDialog && !detailDialog.open) {
        openDialog(detailDialog);
    }

    // Re-verify ownership with the backend for this specific report ID whenever opened
    if (candidateKey) {
        fetch(`${API_BASE}/items/${encodeURIComponent(currentId)}/verify-owner`, {
            method: 'POST',
            headers: {
                [OWNER_TOKEN_HEADER]: candidateKey
            }
        })
            .then((response) => {
                const isValidOwner = response.ok;
                if (isValidOwner) {
                    verifiedOwnedReportIds.add(currentId);
                } else {
                    verifiedOwnedReportIds.delete(currentId);
                    if (response.status === 403 || response.status === 404) {
                        removeReportOwnerKey(currentId);
                    }
                }
                if (currentId === String(item.id)) {
                    renderDetailModalContent(item, isValidOwner);
                }
                renderBoard();
            })
            .catch(() => {
                // Keep current state on transient network failure
            });
    } else {
        verifiedOwnedReportIds.delete(currentId);
    }
}

$('#items')?.addEventListener('click', (event) => {
    const itemButton = event.target.closest('[data-id]');
    if (itemButton) {
        showDetail(itemButton.dataset.id);
    }
});

async function updateReportStatus(itemId, nextStatus) {
    const ownerKey = getReportOwnerKey(itemId);
    if (!ownerKey) {
        toast('Only the original person who posted this report can change its status.');
        return;
    }

    try {
        const response = await fetch(
            `${API_BASE}/items/${encodeURIComponent(itemId)}/status?status=${encodeURIComponent(nextStatus)}`,
            {
                method: 'PUT',
                headers: {
                    [OWNER_TOKEN_HEADER]: ownerKey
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

    if (event.target.closest('#resolve-item')) {
        const item = reports.find((report) => report.id === currentId);
        if (!item) {
            toast('Report not found.');
            return;
        }
        if (!isReportOwner(item.id)) {
            toast('Only the original person who posted this report can change its status.');
            return;
        }

        const isCompleted = item.status === 'RESOLVED' || item.status === 'CLAIMED';
        let nextStatus;
        let confirmMessage;

        if (isCompleted) {
            nextStatus = 'OPEN';
            confirmMessage = `Are you sure you want to reopen this ${item.reportType.toLowerCase()} item report and return it to active listings?`;
        } else if (item.reportType === 'Found') {
            nextStatus = 'CLAIMED';
            confirmMessage = 'Are you sure you want to mark this found item report as Claimed?';
        } else {
            nextStatus = 'RESOLVED';
            confirmMessage = 'Are you sure you want to mark this lost item report as Returned?';
        }

        if (!window.confirm(confirmMessage)) {
            return;
        }

        await updateReportStatus(currentId, nextStatus);
        return;
    }

    if (event.target.closest('#edit-item')) {
        const item = reports.find((report) => report.id === currentId);
        if (!item || !form) {
            toast('Report not found.');
            return;
        }
        if (!isReportOwner(item.id)) {
            toast('Only the original person who posted this report can edit it.');
            return;
        }

        ensureYourNameFieldInForm();
        $('#detail-dialog')?.close();

        form.reset();
        photoBlob = null;
        photoPreviewUrl = '';
        photoPending = false;
        photoTask++;

        form.elements.type.value = item.reportType;
        form.elements.type.disabled = true;
        form.elements.category.value = item.category;
        form.elements.postedBy.value = item.postedBy;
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
        const ownerKey = getReportOwnerKey(currentId);
        if (!ownerKey) {
            toast('Only the original person who posted this report can delete it.');
            return;
        }

        const confirmed = window.confirm(
            'Are you sure you want to permanently delete this report?'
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
                        [OWNER_TOKEN_HEADER]: ownerKey
                    }
                }
            );

            if (!response.ok) {
                throw new Error(
                    await getApiError(response, 'Could not delete the report.')
                );
            }

            removeReportOwnerKey(currentId);
            await loadBackendReports();
            $('#detail-dialog')?.close();
            currentId = null;
            toast('Report deleted from database.');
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

    ensureYourNameFieldInForm();
    form.reset();
    clearSelectedPhoto();

    delete form.dataset.editId;
    delete form.dataset.editImagePath;
    delete form.dataset.editStatus;

    form.elements.type.disabled = false;
    form.elements.type.value = reportType === 'Found' ? 'Found' : 'Lost';
    if (form.elements.postedBy) {
        form.elements.postedBy.value = '';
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

// Validate the selected photo and return the original file so the full-resolution image is uploaded without re-compression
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
                resolve({ blob: file, previewUrl: reader.result });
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

// Upload the original photo File/Blob directly to Spring Boot via FormData
async function uploadPhotoBlob(blob) {
    const uploadForm = new FormData();
    const uploadFileName = (blob && blob.name) ? blob.name : 'item-photo.jpg';
    uploadForm.append('file', blob, uploadFileName);

    const uploadResponse = await fetch(`${API_BASE}/photos`, {
        method: 'POST',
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

    ensureYourNameFieldInForm();

    if (photoPending) {
        $('#form-error').textContent =
            'Your photo is still being prepared. Please try again in a moment.';
        return;
    }

    const requiredFields = ['postedBy', 'title', 'location', 'description', 'contact'];
    const hasEmptyField = requiredFields.some((fieldName) => {
        return !form.elements[fieldName]?.value.trim();
    });

    if (hasEmptyField) {
        $('#form-error').textContent =
            'Please complete all required fields, including Your name.';
        return;
    }

    const date = form.elements.date.value;
    if (!date || date > today()) {
        $('#form-error').textContent = 'Report date cannot be in the future.';
        return;
    }

    const postedBy = form.elements.postedBy.value.trim();
    const type = form.elements.type.value;
    const isEditing = Boolean(form.dataset.editId);
    const editId = form.dataset.editId;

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
            postedBy: postedBy
        };

        let response;
        if (isEditing) {
            const ownerKey = getReportOwnerKey(editId);
            if (!ownerKey) {
                throw new Error('Forbidden: Missing private report owner key. Only the original person who posted this report can edit it.');
            }
            response = await fetch(`${API_BASE}/items/${encodeURIComponent(editId)}`, {
                method: 'PUT',
                headers: {
                    'Content-Type': 'application/json',
                    [OWNER_TOKEN_HEADER]: ownerKey
                },
                body: JSON.stringify(itemData)
            });
        } else {
            const endpoint = type === 'Found' ? '/items/found' : '/items/lost';
            response = await fetch(`${API_BASE}${endpoint}`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json'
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

        const savedItem = await response.json();

        if (!isEditing && savedItem && savedItem.itemId && savedItem.ownerToken) {
            saveReportOwnerKey(savedItem.itemId, savedItem.ownerToken);
        }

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
                ? `Report updated! Posted by: ${savedItem.postedBy || postedBy}`
                : `Report saved! Posted by: ${savedItem.postedBy || postedBy}`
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
    ensureYourNameFieldInForm();
    ensureImageLightbox();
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
