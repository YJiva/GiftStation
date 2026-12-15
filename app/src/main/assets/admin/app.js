(function () {
    'use strict';

    var PLACEHOLDER_VALUE = '__choose';
    var MUSIC_LIMIT_BYTES = 50 * 1024 * 1024;
    var MUSIC_EXTENSION_RE = /\.(mp3|m4a|aac|wav|ogg|flac|webm|amr|3gp)$/i;
    var COLOR_RE = /^#[0-9a-fA-F]{3}([0-9a-fA-F]{3})?$/;
    var MAX_TOASTS = 4;

    var TYPE_META = {
        text: { label: '文字', chipClass: 'type-chip--text' },
        image: { label: '图片', chipClass: 'type-chip--image' },
        video: { label: '视频', chipClass: 'type-chip--video' },
        audio: { label: '语音', chipClass: 'type-chip--audio' },
        bow: { label: '膜拜', chipClass: 'type-chip--bow' }
    };
    var UNKNOWN_GIFT_META = { label: '礼物', chipClass: 'type-chip--other' };

    var MEDIA_META = {
        image: {
            label: '图片',
            fileLabel: '图片文件',
            accept: 'image/*',
            formatText: 'JPG / PNG / GIF / WebP',
            limitText: '20MB',
            limitBytes: 20 * 1024 * 1024
        },
        video: {
            label: '视频',
            fileLabel: '视频文件',
            accept: 'video/*',
            formatText: 'MP4 / WebM / 3GP',
            limitText: '300MB',
            limitBytes: 300 * 1024 * 1024
        },
        audio: {
            label: '音频',
            fileLabel: '音频文件',
            accept: 'audio/*',
            formatText: 'MP3 / M4A / AAC / WAV / OGG / FLAC 等',
            limitText: '80MB',
            limitBytes: 80 * 1024 * 1024
        }
    };

    var TOAST_ICONS = { success: '✅', error: '⚠️', info: 'ℹ️' };
    var CONNECTION_ERROR = '无法连接电视管理服务，请确认电视上的礼物驿站仍在运行，并且当前设备与电视在同一局域网。';

    var state = {
        data: null,
        selectedId: null,
        gifts: [],
        giftsLoaded: false,
        giftsLoading: false,
        giftsError: '',
        giftSeq: 0,
        eventDirty: false,
        busy: null,
        lastUpdated: null,
        eventSubmitting: false,
        giftSubmitting: false,
        giftEditing: null
    };

    var els = {};
    var booting = false;
    var fallbackLastFocus = null;

    /* ---------------------------------------------------------------------- */
    /* Small helpers                                                          */
    /* ---------------------------------------------------------------------- */

    function byId(id) {
        return document.getElementById(id);
    }

    function make(tag, className, text) {
        var node = document.createElement(tag);
        if (className) {
            node.className = className;
        }
        if (text !== undefined && text !== null) {
            node.textContent = String(text);
        }
        return node;
    }

    function clearNode(node) {
        if (!node) {
            return;
        }
        while (node.firstChild) {
            node.removeChild(node.firstChild);
        }
    }

    function roleNode(root, role) {
        return root.querySelector('[data-role="' + role + '"]');
    }

    function cloneTemplate(template) {
        return template.content.firstElementChild.cloneNode(true);
    }

    function appendOption(select, value, label, disabled) {
        var option = document.createElement('option');
        option.value = value === null || value === undefined ? '' : String(value);
        option.textContent = label === null || label === undefined ? '' : String(label);
        if (disabled) {
            option.disabled = true;
        }
        select.appendChild(option);
        return option;
    }

    function sameId(a, b) {
        if (a === null || a === undefined || b === null || b === undefined) {
            return false;
        }
        return String(a) === String(b);
    }

    function getErrorMessage(error) {
        if (error && typeof error.message === 'string' && error.message) {
            return error.message;
        }
        if (typeof error === 'string' && error) {
            return error;
        }
        return '操作失败，请稍后重试。';
    }

    function pad2(value) {
        return value < 10 ? '0' + value : String(value);
    }

    function formatDateTime(ms) {
        var n = Number(ms);
        if (!Number.isFinite(n) || n <= 0) {
            return '';
        }
        var date = new Date(n);
        if (isNaN(date.getTime())) {
            return '';
        }
        return date.getFullYear() + '-' + pad2(date.getMonth() + 1) + '-' + pad2(date.getDate()) +
            ' ' + pad2(date.getHours()) + ':' + pad2(date.getMinutes());
    }

    function formatDateForInput(ms) {
        var n = Number(ms);
        if (!Number.isFinite(n) || n <= 0) {
            return '';
        }
        var date = new Date(n);
        if (isNaN(date.getTime())) {
            return '';
        }
        return date.getFullYear() + '-' + pad2(date.getMonth() + 1) + '-' + pad2(date.getDate()) +
            'T' + pad2(date.getHours()) + ':' + pad2(date.getMinutes());
    }

    function parseDateTimeInput(value) {
        if (!value) {
            return 0;
        }
        var parsed = new Date(value).getTime();
        return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
    }

    function validateEventTimes(start, end) {
        if ((start > 0) !== (end > 0)) {
            return '请同时设置布置开始和布置截止时间。';
        }
        if (start > 0 && end <= start) {
            return '布置截止时间必须晚于布置开始时间。';
        }
        return '';
    }

    function formatClock(ms) {
        var n = Number(ms);
        if (!Number.isFinite(n) || n <= 0) {
            return '—';
        }
        var date = new Date(n);
        if (isNaN(date.getTime())) {
            return '—';
        }
        return pad2(date.getHours()) + ':' + pad2(date.getMinutes()) + ':' + pad2(date.getSeconds());
    }

    function trimFixed(value, digits) {
        return value.toFixed(digits).replace(/\.0+$/, '');
    }

    function formatBytes(bytes) {
        var n = Number(bytes);
        if (!Number.isFinite(n) || n < 0) {
            return '0 B';
        }
        if (n < 1024) {
            return Math.round(n) + ' B';
        }
        if (n < 1024 * 1024) {
            return trimFixed(n / 1024, 1) + ' KB';
        }
        return trimFixed(n / (1024 * 1024), 1) + ' MB';
    }

    function formatDuration(ms) {
        var n = Number(ms);
        if (!Number.isFinite(n) || n <= 0) {
            return '';
        }
        var total = Math.floor(n / 1000);
        var seconds = total % 60;
        var minutes = Math.floor(total / 60) % 60;
        var hours = Math.floor(total / 3600);
        if (hours > 0) {
            return pad2(hours) + ':' + pad2(minutes) + ':' + pad2(seconds);
        }
        return pad2(minutes) + ':' + pad2(seconds);
    }

    function isMediaType(type) {
        return type === 'image' || type === 'video' || type === 'audio';
    }

    function isTextType(type) {
        return type === 'text' || type === 'bow';
    }

    function getTypeMeta(type) {
        return TYPE_META[type] || UNKNOWN_GIFT_META;
    }

    /* ---------------------------------------------------------------------- */
    /* Safe URL / colour helpers                                              */
    /* ---------------------------------------------------------------------- */

    function safeMediaUrl(value) {
        if (typeof value !== 'string') {
            return '';
        }
        var raw = value.trim();
        if (!raw) {
            return '';
        }
        var parsed;
        try {
            parsed = new URL(raw, window.location.href);
        } catch (error) {
            return '';
        }
        if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
            return '';
        }
        if (parsed.origin !== window.location.origin) {
            return '';
        }
        var path = parsed.pathname + parsed.search + parsed.hash;
        if (path.indexOf('//') === 0) {
            return '';
        }
        return path;
    }

    function safeHttpUrl(value) {
        if (typeof value !== 'string') {
            return '';
        }
        var raw = value.trim();
        if (!raw) {
            return '';
        }
        try {
            var parsed = new URL(raw);
            if (parsed.protocol === 'http:' || parsed.protocol === 'https:') {
                return parsed.href;
            }
        } catch (error) {
            /* invalid URL */
        }
        return '';
    }

    function safeColor(value) {
        if (typeof value !== 'string') {
            return '';
        }
        return COLOR_RE.test(value) ? value : '';
    }

    /* ---------------------------------------------------------------------- */
    /* Toast                                                                  */
    /* ---------------------------------------------------------------------- */

    function showToast(message, type) {
        var text = message === null || message === undefined ? '' : String(message);
        if (!text || !els.toastRegion) {
            return;
        }
        var kind = type === 'error' || type === 'success' ? type : 'info';
        while (els.toastRegion.children.length >= MAX_TOASTS) {
            els.toastRegion.removeChild(els.toastRegion.firstChild);
        }

        var toast = make('div', 'toast toast--' + kind);
        toast.setAttribute('role', kind === 'error' ? 'alert' : 'status');

        var icon = make('span', 'toast-icon', TOAST_ICONS[kind]);
        icon.setAttribute('aria-hidden', 'true');
        var content = make('span', 'toast-message', text);
        var close = make('button', 'toast-close', '×');
        close.type = 'button';
        close.setAttribute('aria-label', '关闭提示');
        close.addEventListener('click', function () {
            dismissToast(toast);
        });

        toast.appendChild(icon);
        toast.appendChild(content);
        toast.appendChild(close);
        els.toastRegion.appendChild(toast);

        toast._dismissTimer = window.setTimeout(function () {
            dismissToast(toast);
        }, kind === 'error' ? 7000 : 3800);
    }

    function dismissToast(toast) {
        if (!toast || !toast.parentNode) {
            return;
        }
        if (toast._dismissTimer) {
            window.clearTimeout(toast._dismissTimer);
            toast._dismissTimer = null;
        }
        toast.classList.add('toast--out');
        window.setTimeout(function () {
            if (toast.parentNode) {
                toast.parentNode.removeChild(toast);
            }
        }, 210);
    }

    /* ---------------------------------------------------------------------- */
    /* API                                                                    */
    /* ---------------------------------------------------------------------- */

    function buildUrl(path, params) {
        if (!params) {
            return path;
        }
        var search = new URLSearchParams();
        Object.keys(params).forEach(function (key) {
            var value = params[key];
            if (value === undefined || value === null) {
                return;
            }
            search.append(key, String(value));
        });
        var query = search.toString();
        return query ? path + '?' + query : path;
    }

    async function apiRequest(path, params, method) {
        var httpMethod = method || 'GET';
        var response;
        try {
            response = await fetch(buildUrl(path, params), {
                method: httpMethod,
                cache: 'no-store',
                credentials: 'same-origin'
            });
        } catch (error) {
            throw new Error(CONNECTION_ERROR);
        }

        var data = null;
        try {
            data = await response.json();
        } catch (error) {
            data = null;
        }

        if (!response.ok || !data || data.ok !== true) {
            var message = data && typeof data.message === 'string' && data.message
                ? data.message
                : '请求失败（HTTP ' + response.status + '）。';
            throw new Error(message);
        }
        return data;
    }

    function uploadBinary(path, params, file, onProgress) {
        return new Promise(function (resolve, reject) {
            var xhr = new XMLHttpRequest();
            var settled = false;

            function fail(message) {
                if (settled) {
                    return;
                }
                settled = true;
                reject(new Error(message));
            }

            function readResponse() {
                var data = null;
                try {
                    data = JSON.parse(xhr.responseText);
                } catch (error) {
                    data = null;
                }
                return data;
            }

            try {
                xhr.open('POST', buildUrl(path, params), true);
                xhr.setRequestHeader('Content-Type', file.type || 'application/octet-stream');
            } catch (error) {
                fail('无法开始上传：' + getErrorMessage(error));
                return;
            }

            xhr.upload.onprogress = function (event) {
                if (typeof onProgress !== 'function' || settled) {
                    return;
                }
                if (event && event.lengthComputable && event.total > 0) {
                    onProgress(Math.max(0, Math.min(100, Math.round((event.loaded / event.total) * 100))));
                } else {
                    onProgress(null);
                }
            };

            xhr.onload = function () {
                if (settled) {
                    return;
                }
                var data = readResponse();
                if (xhr.status >= 200 && xhr.status < 300 && data && data.ok === true) {
                    settled = true;
                    resolve(data);
                    return;
                }
                var message = data && typeof data.message === 'string' && data.message ? data.message : '';
                if (!message) {
                    if (xhr.status === 413) {
                        message = '文件太大，服务器拒绝接收。';
                    } else if (xhr.status >= 200 && xhr.status < 300) {
                        message = '服务器返回了无法识别的内容。';
                    } else {
                        message = '上传失败（HTTP ' + xhr.status + '）。';
                    }
                }
                fail(message);
            };

            xhr.onerror = function () {
                fail('上传失败：网络连接中断，请确认电视仍在运行并重试。');
            };
            xhr.onabort = function () {
                fail('上传已取消。');
            };
            xhr.ontimeout = function () {
                fail('上传超时，请重试。');
            };

            try {
                xhr.send(file);
            } catch (error) {
                fail('上传失败：' + getErrorMessage(error));
            }
        });
    }

    /* ---------------------------------------------------------------------- */
    /* Dialog helpers                                                         */
    /* ---------------------------------------------------------------------- */

    function isDialogOpen(dialog) {
        return !!dialog && (dialog.open === true || dialog.hasAttribute('open'));
    }

    function openDialog(dialog) {
        if (!dialog || isDialogOpen(dialog)) {
            return;
        }
        if (typeof dialog.showModal === 'function') {
            try {
                dialog.showModal();
                document.documentElement.classList.add('modal-open');
                return;
            } catch (error) {
                /* Fall back to a manually positioned dialog below. */
            }
        }
        fallbackLastFocus = document.activeElement;
        dialog.classList.add('modal--fallback');
        dialog.setAttribute('open', '');
        document.documentElement.classList.add('modal-open');
    }

    function closeDialog(dialog) {
        if (!dialog || !isDialogOpen(dialog)) {
            return;
        }
        if (!dialog.classList.contains('modal--fallback') && typeof dialog.close === 'function') {
            try {
                dialog.close();
                return;
            } catch (error) {
                /* Fall through to the manual close path. */
            }
        }
        var restoreFocus = fallbackLastFocus;
        dialog.removeAttribute('open');
        dialog.classList.remove('modal--fallback');
        handleDialogClosed(dialog);
        if (restoreFocus && typeof restoreFocus.focus === 'function') {
            try {
                restoreFocus.focus();
            } catch (error) {
                /* Ignore focus restoration failures. */
            }
        }
        if (fallbackLastFocus === restoreFocus) {
            fallbackLastFocus = null;
        }
    }

    function handleDialogClosed(dialog) {
        if (dialog === els.giftDialog) {
            resetGiftDialogAfterClose();
        } else if (dialog === els.eventDialog) {
            resetEventDialogAfterClose();
        }
        if (!isDialogOpen(els.giftDialog) && !isDialogOpen(els.eventDialog)) {
            document.documentElement.classList.remove('modal-open');
        }
    }

    function handleGlobalKeydown(event) {
        if (event.key !== 'Escape') {
            return;
        }
        var dialog = null;
        if (isDialogOpen(els.giftDialog)) {
            dialog = els.giftDialog;
        } else if (isDialogOpen(els.eventDialog)) {
            dialog = els.eventDialog;
        }
        if (!dialog) {
            return;
        }
        if (dialog === els.giftDialog && state.giftSubmitting) {
            event.preventDefault();
            return;
        }
        if (dialog === els.eventDialog && state.eventSubmitting) {
            event.preventDefault();
            return;
        }
        if (dialog.classList.contains('modal--fallback')) {
            event.preventDefault();
            closeDialog(dialog);
        }
    }

    /* ---------------------------------------------------------------------- */
    /* Data helpers                                                           */
    /* ---------------------------------------------------------------------- */

    function normalizeState(data) {
        if (!data || typeof data !== 'object' || !Array.isArray(data.events)) {
            throw new Error('服务器返回的数据格式不正确。');
        }
        data.events = data.events.filter(function (event) {
            return event && typeof event === 'object';
        });
        if (!Array.isArray(data.themes)) {
            data.themes = [];
        }
        if (!Array.isArray(data.musicPresets)) {
            data.musicPresets = [];
        }
        return data;
    }

    function chooseEventId(data, preferredId, previousId) {
        var events = data.events;

        function hasEvent(id) {
            if (id === null || id === undefined) {
                return false;
            }
            for (var i = 0; i < events.length; i++) {
                if (sameId(events[i].id, id)) {
                    return true;
                }
            }
            return false;
        }

        function idOf(id) {
            for (var i = 0; i < events.length; i++) {
                if (sameId(events[i].id, id)) {
                    return events[i].id;
                }
            }
            return null;
        }

        if (hasEvent(preferredId)) {
            return idOf(preferredId);
        }
        if (hasEvent(previousId)) {
            return idOf(previousId);
        }
        if (hasEvent(data.activeId)) {
            return idOf(data.activeId);
        }
        return events.length ? events[0].id : null;
    }

    function findEventIn(data, id) {
        if (!data || !data.events) {
            return null;
        }
        for (var i = 0; i < data.events.length; i++) {
            if (sameId(data.events[i].id, id)) {
                return data.events[i];
            }
        }
        return null;
    }

    function findEventById(id) {
        return findEventIn(state.data, id);
    }

    function getSelectedEvent() {
        if (!state.data || state.selectedId === null) {
            return null;
        }
        return findEventById(state.selectedId);
    }

    function getActiveEvent() {
        if (!state.data) {
            return null;
        }
        var events = state.data.events;
        for (var i = 0; i < events.length; i++) {
            if (events[i].active === true) {
                return events[i];
            }
        }
        return findEventIn(state.data, state.data.activeId);
    }

    function eventIsCurrent(event) {
        if (!event) {
            return false;
        }
        return event.active === true || (state.data && sameId(event.id, state.data.activeId));
    }

    function getTheme(themeId) {
        var themes = state.data && Array.isArray(state.data.themes) ? state.data.themes : [];
        for (var i = 0; i < themes.length; i++) {
            if (sameId(themes[i].id, themeId)) {
                return themes[i];
            }
        }
        return null;
    }

    function getWrapsForTheme(themeId) {
        var theme = getTheme(themeId);
        return theme && Array.isArray(theme.wraps) ? theme.wraps : [];
    }

    function getWrap(themeId, wrapId) {
        var wraps = getWrapsForTheme(themeId);
        for (var i = 0; i < wraps.length; i++) {
            if (sameId(wraps[i].id, wrapId)) {
                return wraps[i];
            }
        }
        return null;
    }

    function findPresetById(id) {
        var presets = state.data && Array.isArray(state.data.musicPresets) ? state.data.musicPresets : [];
        for (var i = 0; i < presets.length; i++) {
            if (sameId(presets[i].id, id)) {
                return presets[i];
            }
        }
        return null;
    }

    function getBgmInfo(event) {
        var source = event && typeof event.bgmSource === 'string' ? event.bgmSource : '';
        var url = event && typeof event.bgmUrl === 'string' ? event.bgmUrl : '';
        var presetSourceId = null;
        if (source.indexOf('preset:') === 0) {
            presetSourceId = source.substring('preset:'.length);
        }
        var preset = presetSourceId === null ? null : findPresetById(presetSourceId);
        var isCustom = source.indexOf('file:') === 0 || url.indexOf('/api/music/custom') === 0;
        return {
            source: source,
            url: url,
            isCustom: isCustom,
            presetSourceId: presetSourceId,
            preset: preset
        };
    }

    function getEventStatus(event, now) {
        var unlockAt = Number(event && event.unlockAt);
        if (!Number.isFinite(unlockAt) || unlockAt <= 0) {
            return { key: 'unset', label: '未设置时间' };
        }
        if (now >= unlockAt) {
            return { key: 'open', label: '已开启' };
        }
        return { key: 'upcoming', label: '即将开启' };
    }

    function toCount(value) {
        var n = Number(value);
        return Number.isFinite(n) && n > 0 ? Math.floor(n) : 0;
    }

    /* ---------------------------------------------------------------------- */
    /* Busy state                                                             */
    /* ---------------------------------------------------------------------- */

    function setBusy(kind) {
        state.busy = kind || null;
        syncBusyState();
    }

    function syncBusyState() {
        if (!els.appShell) {
            return;
        }
        var busy = Boolean(state.busy);
        var selected = getSelectedEvent();
        var hasEvent = !!selected;
        var isCurrent = eventIsCurrent(selected);

        els.refreshBtn.disabled = busy;
        els.refreshBtn.setAttribute('aria-busy', state.busy === 'refresh' ? 'true' : 'false');
        els.refreshLabel.textContent = state.busy === 'refresh' ? '刷新中…' : '刷新';

        els.newEventBtn.disabled = busy;
        if (els.emptyNewEventBtn) {
            els.emptyNewEventBtn.disabled = busy;
        }
        els.saveEventBtn.disabled = busy || !hasEvent;
        els.saveEventLabel.textContent = state.busy === 'event-save' ? '保存中…' : '保存宴会';
        els.activateBtn.disabled = busy || !hasEvent || isCurrent;
        els.activateEventLabel.textContent = state.busy === 'event-activate'
            ? '切换中…'
            : (isCurrent ? '已是当前宴会' : '设为当前宴会');
        els.deleteEventBtn.disabled = busy || !hasEvent;
        els.deleteEventLabel.textContent = state.busy === 'event-delete' ? '删除中…' : '删除宴会';
        els.addGiftBtn.disabled = busy || !hasEvent;
        els.eventForm.setAttribute('aria-busy', state.busy === 'event-save' ? 'true' : 'false');

        if (els.eventDirtyHint) {
            els.eventDirtyHint.hidden = !state.eventDirty;
        }

        var cards = els.eventList.querySelectorAll('.event-card');
        for (var i = 0; i < cards.length; i++) {
            cards[i].disabled = busy;
        }
        var giftButtons = els.giftArea.querySelectorAll('button');
        for (var j = 0; j < giftButtons.length; j++) {
            giftButtons[j].disabled = busy;
        }

        els.presetSelect.disabled = busy || !hasEvent;
        els.applyPresetBtn.disabled = busy || !hasEvent || els.presetSelect.value === PLACEHOLDER_VALUE;
        els.applyPresetLabel.textContent = state.busy === 'music-apply' ? '应用中…' : '应用预置';
        els.bgmFile.disabled = busy || !hasEvent;
        els.bgmUploadBtn.disabled = busy || !hasEvent;
        els.bgmUploadLabel.textContent = state.busy === 'music-upload' ? '上传中…' : '上传并设为背景音乐';
    }

    /* ---------------------------------------------------------------------- */
    /* Selection and gift loading                                             */
    /* ---------------------------------------------------------------------- */

    function clearGiftState() {
        state.giftSeq += 1;
        state.gifts = [];
        state.giftsLoaded = false;
        state.giftsLoading = false;
        state.giftsError = '';
    }

    function clearGiftArea() {
        clearNode(els.giftArea);
        els.giftArea.setAttribute('aria-busy', 'false');
    }

    function selectEvent(id) {
        if (state.busy) {
            return;
        }
        var event = findEventById(id);
        if (!event || sameId(state.selectedId, event.id)) {
            return;
        }
        state.selectedId = event.id;
        state.eventDirty = false;
        clearGiftState();
        resetMusicUploadInput();
        renderAll({ preserveEventDraft: false });
        loadGifts(event.id);
    }

    async function loadGifts(eventId) {
        if (!sameId(state.selectedId, eventId)) {
            return;
        }
        var seq = ++state.giftSeq;
        state.gifts = [];
        state.giftsLoaded = false;
        state.giftsLoading = true;
        state.giftsError = '';
        renderGifts();

        try {
            var data = await apiRequest('/api/gifts', { eventId: eventId }, 'GET');
            if (seq !== state.giftSeq || !sameId(state.selectedId, eventId)) {
                return;
            }
            state.gifts = Array.isArray(data.gifts) ? data.gifts.filter(function (gift) {
                return gift && typeof gift === 'object';
            }) : [];
            state.giftsLoaded = true;
            state.giftsLoading = false;
            state.giftsError = '';
            renderGifts();
        } catch (error) {
            if (seq !== state.giftSeq || !sameId(state.selectedId, eventId)) {
                return;
            }
            state.gifts = [];
            state.giftsLoaded = false;
            state.giftsLoading = false;
            state.giftsError = getErrorMessage(error);
            renderGifts();
            showToast('礼物加载失败：' + state.giftsError, 'error');
        }
    }

    async function refreshFull(options) {
        var opts = options || {};
        var data = await apiRequest('/api/state', null, 'GET');
        var result = commitState(data, opts);
        var shouldReloadGifts = opts.reloadGifts !== false || result.changed;
        if (shouldReloadGifts) {
            if (state.selectedId !== null) {
                await loadGifts(state.selectedId);
            } else {
                clearGiftArea();
                els.giftCount.textContent = '0';
            }
        }
        return result;
    }

    function commitState(data, options) {
        var opts = options || {};
        var previous = state.selectedId;
        var normalized = normalizeState(data);
        var next = chooseEventId(normalized, opts.preferredId, previous);
        var changed = !sameId(next, previous);

        state.data = normalized;
        state.selectedId = next;
        state.lastUpdated = Date.now();

        if (changed) {
            state.eventDirty = false;
            clearGiftState();
            resetMusicUploadInput();
            clearGiftArea();
            els.giftCount.textContent = '0';
        } else if (!opts.preserveDraft) {
            state.eventDirty = false;
        }

        renderAll({ preserveEventDraft: Boolean(opts.preserveDraft) });
        return { changed: changed };
    }

    /* ---------------------------------------------------------------------- */
    /* Rendering                                                              */
    /* ---------------------------------------------------------------------- */

    function renderAll(options) {
        if (!state.data) {
            return;
        }
        var opts = options || {};
        renderTopInfo();
        renderEventList();
        if (state.selectedId === null) {
            els.noEventPanel.hidden = false;
            els.eventWorkspace.hidden = true;
            els.giftCount.textContent = '0';
        } else {
            els.noEventPanel.hidden = true;
            els.eventWorkspace.hidden = false;
            renderEventEditor(Boolean(opts.preserveEventDraft));
            renderMusic();
        }
        syncBusyState();
    }

    function renderTopInfo() {
        var data = state.data;
        var guestRaw = data.guestUrl === null || data.guestUrl === undefined
            ? ''
            : String(data.guestUrl).trim();
        var guestHref = safeHttpUrl(guestRaw);

        if (guestRaw && guestHref) {
            els.guestLink.hidden = false;
            els.guestLink.href = guestHref;
            els.guestLink.textContent = guestRaw;
            els.guestEmpty.hidden = true;
        } else {
            els.guestLink.hidden = true;
            els.guestLink.removeAttribute('href');
            els.guestLink.textContent = '';
            els.guestEmpty.hidden = false;
            els.guestEmpty.textContent = guestRaw || '暂无地址';
        }

        var activeEvent = getActiveEvent();
        var channelOn = Boolean(activeEvent && activeEvent.channelActive === true);
        els.topChannelPill.classList.toggle('status-pill--on', channelOn);
        els.topChannelPill.classList.toggle('status-pill--off', !channelOn);
        els.topChannelText.textContent = channelOn ? '通道开启中' : '通道未开启';
        if (!activeEvent) {
            els.topChannelHint.textContent = '当前没有可用宴会';
        } else if (channelOn) {
            els.topChannelHint.textContent = '当前宴会：' + (activeEvent.name || '未命名宴会');
        } else {
            els.topChannelHint.textContent = '当前宴会：' + (activeEvent.name || '未命名宴会') + ' · 可在电视上开启';
        }
        if (!guestRaw) {
            els.guestHint.textContent = '在电视上开启二维码通道后会显示地址。';
        } else if (channelOn) {
            els.guestHint.textContent = '手机扫码后会打开这个地址。';
        } else {
            els.guestHint.textContent = '二维码通道当前未开启，链接可能暂时无法使用。';
        }

        var port = data.adminPort;
        els.adminPort.textContent = port === null || port === undefined || port === '' || String(port) === '0'
            ? '—'
            : String(port);
        els.updatedHint.textContent = '最后更新 ' + formatClock(state.lastUpdated);
    }

    function renderEventList() {
        var events = state.data.events;
        els.eventCount.textContent = '共 ' + events.length + ' 个宴会';
        clearNode(els.eventList);

        if (!events.length) {
            els.eventList.appendChild(make('div', 'event-list-empty', '还没有宴会，点击“新建宴会”开始吧。'));
            return;
        }

        var now = Date.now();
        for (var i = 0; i < events.length; i++) {
            (function (event) {
                var card = cloneTemplate(els.eventCardTemplate);
                var isCurrent = eventIsCurrent(event);
                var selected = sameId(event.id, state.selectedId);
                var status = getEventStatus(event, now);
                var start = formatDateTime(event.prepareStart);
                var end = formatDateTime(event.prepareEnd);
                var prepareText;
                if (!start && !end) {
                    prepareText = '未设置';
                } else {
                    prepareText = (start || '未设置') + ' → ' + (end || '未设置');
                }

                card.setAttribute('aria-pressed', selected ? 'true' : 'false');
                roleNode(card, 'name').textContent = event.name || '未命名宴会';
                roleNode(card, 'current').hidden = !isCurrent;

                var timeBadge = roleNode(card, 'timeBadge');
                timeBadge.className = 'badge badge--' + status.key;
                timeBadge.textContent = status.label;

                var channelEl = roleNode(card, 'channel');
                channelEl.hidden = !isCurrent;
                if (isCurrent) {
                    var channelOn = event.channelActive === true;
                    channelEl.classList.toggle('is-on', channelOn);
                    roleNode(card, 'channelText').textContent = channelOn
                        ? '手机二维码通道开启中'
                        : '手机二维码未开启';
                }

                roleNode(card, 'prepare').textContent = prepareText;
                roleNode(card, 'unlock').textContent = formatDateTime(event.unlockAt) || '未设置';
                roleNode(card, 'giftCount').textContent = toCount(event.giftCount) + ' 份';

                card.addEventListener('click', function () {
                    selectEvent(event.id);
                });
                els.eventList.appendChild(card);
            })(events[i]);
        }
    }

    function renderEventEditor(preserveDraft) {
        var event = getSelectedEvent();
        if (!event) {
            return;
        }
        clearFormError(els.eventFormError);

        var isCurrent = eventIsCurrent(event);
        var status = getEventStatus(event, Date.now());
        els.selectedEventTitle.textContent = event.name || '未命名宴会';
        els.selectedCurrentBadge.hidden = !isCurrent;
        els.selectedTimeBadge.className = 'badge badge--' + status.key;
        els.selectedTimeBadge.textContent = status.label;

        if (isCurrent) {
            var channelOn = event.channelActive === true;
            els.selectedChannelLine.classList.toggle('is-on', channelOn);
            els.selectedChannelLine.classList.toggle('is-off', !channelOn);
            els.selectedChannelText.textContent = channelOn
                ? '手机二维码通道开启中'
                : '手机二维码未开启';
        } else {
            els.selectedChannelLine.classList.remove('is-on');
            els.selectedChannelLine.classList.add('is-off');
            els.selectedChannelText.textContent = '尚未设为当前宴会';
        }

        var keepDraft = Boolean(preserveDraft) && state.eventDirty;
        if (!keepDraft) {
            fillThemeSelect(els.eventTheme, event.theme, event.themeName);
            els.eventName.value = event.name || '';
            els.eventPrepareStart.value = formatDateForInput(event.prepareStart);
            els.eventPrepareEnd.value = formatDateForInput(event.prepareEnd);
            els.eventUnlockAt.value = formatDateForInput(event.unlockAt);
            els.eventNameCount.textContent = els.eventName.value.length + ' / 16';
        }
        els.eventDirtyHint.hidden = !state.eventDirty;
    }

    function fillThemeSelect(select, preferredId, fallbackName) {
        clearNode(select);
        var themes = state.data && Array.isArray(state.data.themes) ? state.data.themes : [];
        var found = false;

        for (var i = 0; i < themes.length; i++) {
            var theme = themes[i];
            if (!theme || theme.id === null || theme.id === undefined || theme.id === '') {
                continue;
            }
            appendOption(select, String(theme.id), theme.name || String(theme.id), false);
            if (sameId(theme.id, preferredId)) {
                found = true;
            }
        }
        if (preferredId !== null && preferredId !== undefined && preferredId !== '' && !found) {
            appendOption(select, String(preferredId), fallbackName || String(preferredId), false);
            found = true;
        }
        if (!select.options.length) {
            appendOption(select, '', '暂无可用主题', true);
            select.value = '';
            return '';
        }
        if (preferredId !== null && preferredId !== undefined && preferredId !== '' && found) {
            select.value = String(preferredId);
        } else {
            select.selectedIndex = 0;
        }
        return select.value;
    }

    function chooseDefaultThemeId() {
        var themes = state.data && Array.isArray(state.data.themes) ? state.data.themes : [];
        var fallback = '';
        for (var i = 0; i < themes.length; i++) {
            var theme = themes[i];
            if (!theme || theme.id === null || theme.id === undefined || theme.id === '') {
                continue;
            }
            if (String(theme.id) === 'christmas') {
                return String(theme.id);
            }
            if (!fallback) {
                fallback = String(theme.id);
            }
        }
        return fallback;
    }

    function fillCreateBgmOptions() {
        clearNode(els.createBgm);
        appendOption(els.createBgm, '', '无背景音乐', false);
        var presets = state.data && Array.isArray(state.data.musicPresets) ? state.data.musicPresets : [];
        for (var i = 0; i < presets.length; i++) {
            var preset = presets[i];
            if (!preset || preset.id === null || preset.id === undefined || preset.id === '') {
                continue;
            }
            appendOption(els.createBgm, 'preset:' + String(preset.id), preset.name || String(preset.id), false);
        }
        els.createBgm.value = '';
    }

    function renderMusic() {
        var event = getSelectedEvent();
        if (!event) {
            return;
        }
        var info = getBgmInfo(event);
        var displayName = '无';
        if (info.source || info.isCustom) {
            if (event.bgmName) {
                displayName = String(event.bgmName);
            } else if (info.preset) {
                displayName = info.preset.name || String(info.preset.id);
            } else if (info.isCustom) {
                displayName = '自定义音乐';
            }
        }
        els.bgmCurrentName.textContent = displayName;

        var hint;
        if (info.isCustom) {
            hint = '自定义音乐 · 背景音乐在电视首页循环播放。';
        } else if (info.preset) {
            hint = '预置音乐 · 背景音乐在电视首页循环播放。';
        } else if (info.presetSourceId !== null) {
            hint = '当前预置音乐不可用。选择预置音乐或上传文件后，会在电视首页循环播放。';
        } else {
            hint = '当前没有背景音乐。选择预置音乐或上传文件后，会在电视首页循环播放。';
        }
        els.bgmNowHint.textContent = hint;

        var customSrc = info.isCustom ? safeMediaUrl(info.url) : '';
        els.customBgmPlayer.hidden = !customSrc;
        setAudioSource(els.customBgmAudio, customSrc);

        clearNode(els.presetSelect);
        var placeholderLabel;
        if (info.preset) {
            placeholderLabel = '选择预置音乐…';
        } else if (info.isCustom) {
            placeholderLabel = '当前为自定义音乐 · 选择以替换';
        } else if (info.presetSourceId !== null) {
            placeholderLabel = '当前预置音乐不可用 · 选择以替换';
        } else {
            placeholderLabel = '当前无背景音乐';
        }
        appendOption(els.presetSelect, PLACEHOLDER_VALUE, placeholderLabel, true);

        var presets = state.data && Array.isArray(state.data.musicPresets) ? state.data.musicPresets : [];
        for (var i = 0; i < presets.length; i++) {
            var preset = presets[i];
            if (!preset || preset.id === null || preset.id === undefined || preset.id === '') {
                continue;
            }
            appendOption(els.presetSelect, String(preset.id), preset.name || String(preset.id), false);
        }
        appendOption(els.presetSelect, '', '无背景音乐', false);

        if (info.preset) {
            els.presetSelect.value = String(info.preset.id);
        } else {
            els.presetSelect.value = PLACEHOLDER_VALUE;
        }
        updatePresetPreview();
    }

    function setAudioSource(audio, src) {
        if (!audio) {
            return;
        }
        if (!src) {
            try {
                audio.pause();
            } catch (error) {
                /* ignore */
            }
            if (audio.hasAttribute('src')) {
                audio.removeAttribute('src');
                try {
                    audio.load();
                } catch (error) {
                    /* ignore */
                }
            }
            return;
        }
        if (audio.getAttribute('src') !== src) {
            audio.setAttribute('src', src);
            try {
                audio.load();
            } catch (error) {
                /* ignore */
            }
        }
    }

    function updatePresetPreview() {
        var event = getSelectedEvent();
        var value = els.presetSelect.value;
        var preview = els.presetPreviewAudio;
        var hint = els.presetPreviewHint;

        if (!event || value === PLACEHOLDER_VALUE) {
            setAudioSource(preview, '');
            preview.hidden = true;
            hint.hidden = false;
            if (!event) {
                hint.textContent = '选择宴会后可试听预置音乐。';
            } else {
                var info = getBgmInfo(event);
                if (info.isCustom) {
                    hint.textContent = '选择预置音乐可在此试听；应用后会替换当前自定义音乐。';
                } else if (info.presetSourceId !== null) {
                    hint.textContent = '当前预置音乐不可用，请选择其他预置音乐。';
                } else {
                    hint.textContent = '选择预置音乐可在此试听。';
                }
            }
            return;
        }

        if (value === '') {
            setAudioSource(preview, '');
            preview.hidden = true;
            hint.hidden = false;
            hint.textContent = '未试听；应用后将关闭该宴会的背景音乐。';
            return;
        }

        var preset = findPresetById(value);
        if (!preset) {
            setAudioSource(preview, '');
            preview.hidden = true;
            hint.hidden = false;
            hint.textContent = '所选预置音乐不可用，请重新选择。';
            return;
        }

        setAudioSource(preview, '/api/music/preset?id=' + encodeURIComponent(String(preset.id)));
        preview.hidden = false;
        hint.hidden = true;
    }

    function renderGifts() {
        var event = getSelectedEvent();
        if (!event) {
            clearGiftArea();
            els.giftCount.textContent = '0';
            syncBusyState();
            return;
        }

        var count = state.giftsLoaded ? state.gifts.length : toCount(event.giftCount);
        els.giftCount.textContent = String(count);
        clearNode(els.giftArea);

        if (state.giftsLoading || (!state.giftsLoaded && !state.giftsError)) {
            els.giftArea.setAttribute('aria-busy', 'true');
            els.giftArea.appendChild(buildGiftSkeleton());
            syncBusyState();
            return;
        }
        els.giftArea.setAttribute('aria-busy', 'false');

        if (state.giftsError) {
            els.giftArea.appendChild(buildGiftError(event.id, state.giftsError));
            syncBusyState();
            return;
        }

        if (!state.gifts.length) {
            els.giftArea.appendChild(buildGiftEmpty());
            syncBusyState();
            return;
        }

        var gifts = state.gifts.slice();
        gifts.sort(function (a, b) {
            var timeA = Number(a.time);
            var timeB = Number(b.time);
            var safeA = Number.isFinite(timeA) ? timeA : 0;
            var safeB = Number.isFinite(timeB) ? timeB : 0;
            if (safeA !== safeB) {
                return safeB - safeA;
            }
            return Number(b.id) - Number(a.id);
        });
        for (var i = 0; i < gifts.length; i++) {
            els.giftArea.appendChild(buildGiftCard(gifts[i], event));
        }
        syncBusyState();
    }

    function buildGiftSkeleton() {
        var fragment = document.createDocumentFragment();
        fragment.appendChild(make('p', 'skeleton-loading-label', '正在加载礼物…'));
        for (var i = 0; i < 2; i++) {
            var card = make('div', 'skeleton-card');
            card.setAttribute('aria-hidden', 'true');
            card.appendChild(make('div', 'skeleton skeleton-line skeleton-line--short'));
            card.appendChild(make('div', 'skeleton skeleton-block'));
            card.appendChild(make('div', 'skeleton skeleton-line'));
            card.appendChild(make('div', 'skeleton skeleton-line skeleton-line--medium'));
            fragment.appendChild(card);
        }
        return fragment;
    }

    function buildEmptyState(emoji, title, text, extraClass) {
        var box = make('div', 'empty-state' + (extraClass ? ' ' + extraClass : ''));
        var icon = make('div', 'empty-emoji', emoji);
        icon.setAttribute('aria-hidden', 'true');
        box.appendChild(icon);
        box.appendChild(make('p', 'empty-title', title));
        box.appendChild(make('p', 'empty-text', text));
        return box;
    }

    function buildGiftEmpty() {
        return buildEmptyState('🎁', '还没有礼物', '点击“添加礼物”，为这场宴会放入第一份祝福。', '');
    }

    function buildGiftError(eventId, message) {
        var box = buildEmptyState('😕', '礼物加载失败', message || '请稍后重试。', 'empty-state--error');
        box.setAttribute('role', 'alert');
        var retry = make('button', 'btn btn-ghost', '重试');
        retry.type = 'button';
        retry.addEventListener('click', function () {
            if (state.busy) {
                return;
            }
            loadGifts(eventId);
        });
        box.appendChild(retry);
        return box;
    }

    function buildGiftCard(gift, event) {
        var card = cloneTemplate(els.giftCardTemplate);
        var type = typeof gift.type === 'string' ? gift.type : '';
        var meta = getTypeMeta(type);
        var sender = gift.sender && String(gift.sender).trim() ? String(gift.sender).trim() : '匿名朋友';
        var message = gift.message === null || gift.message === undefined ? '' : String(gift.message);

        var typeChip = roleNode(card, 'type');
        typeChip.className = 'type-chip ' + meta.chipClass;
        typeChip.textContent = meta.label;

        var wrap = getWrap(event.theme, gift.wrapId);
        var wrapName = gift.wrapName || (wrap && wrap.name) || '未指定包装';
        roleNode(card, 'wrapName').textContent = wrapName;
        var dots = roleNode(card, 'wrapDots');
        if (wrap) {
            var boxColor = safeColor(wrap.box);
            var lidColor = safeColor(wrap.lid);
            var ribbonColor = safeColor(wrap.ribbon);
            if (boxColor || lidColor || ribbonColor) {
                dots.hidden = false;
                if (boxColor) {
                    roleNode(card, 'dotBox').style.backgroundColor = boxColor;
                }
                if (lidColor) {
                    roleNode(card, 'dotLid').style.backgroundColor = lidColor;
                }
                if (ribbonColor) {
                    roleNode(card, 'dotRibbon').style.backgroundColor = ribbonColor;
                }
            } else {
                dots.hidden = true;
            }
        } else {
            dots.hidden = true;
        }

        var messageEl = roleNode(card, 'message');
        if (message) {
            messageEl.textContent = message;
        } else {
            messageEl.textContent = '（无祝福语）';
            messageEl.classList.add('is-empty');
        }

        roleNode(card, 'sender').textContent = sender;
        roleNode(card, 'time').textContent = formatDateTime(gift.time) || '时间未知';

        var mediaEl = roleNode(card, 'media');
        var audioEl = null;
        if (isMediaType(type)) {
            var mediaUrl = safeMediaUrl(gift.mediaUrl);
            mediaEl.hidden = false;
            if (!mediaUrl) {
                mediaEl.appendChild(make('div', 'media-placeholder', '媒体地址不可用，无法预览。'));
            } else if (type === 'image') {
                var image = document.createElement('img');
                image.className = 'gift-image';
                image.setAttribute('src', mediaUrl);
                image.setAttribute('alt', sender + ' 发送的图片礼物');
                image.setAttribute('loading', 'lazy');
                image.setAttribute('decoding', 'async');
                mediaEl.appendChild(image);
            } else if (type === 'video') {
                var video = document.createElement('video');
                video.className = 'gift-video';
                video.setAttribute('src', mediaUrl);
                video.setAttribute('controls', '');
                video.setAttribute('preload', 'metadata');
                video.setAttribute('playsinline', '');
                video.setAttribute('aria-label', sender + ' 发送的视频礼物');
                mediaEl.appendChild(video);
            } else if (type === 'audio') {
                audioEl = document.createElement('audio');
                audioEl.className = 'gift-audio';
                audioEl.setAttribute('src', mediaUrl);
                audioEl.setAttribute('controls', '');
                audioEl.setAttribute('preload', 'metadata');
                audioEl.setAttribute('aria-label', sender + ' 发送的语音礼物');
                mediaEl.appendChild(audioEl);
            }
        }

        var durationMs = Number(gift.durationMs);
        var durationEl = roleNode(card, 'duration');
        if (type === 'audio') {
            durationEl.hidden = false;
            if (Number.isFinite(durationMs) && durationMs > 0) {
                durationEl.textContent = '时长 ' + formatDuration(durationMs);
            } else {
                durationEl.textContent = '时长未知';
            }
            if (audioEl) {
                audioEl.addEventListener('loadedmetadata', function () {
                    var seconds = audioEl.duration;
                    if (Number.isFinite(seconds) && seconds > 0) {
                        durationEl.textContent = '时长 ' + formatDuration(Math.round(seconds * 1000));
                        durationEl.hidden = false;
                    }
                });
            }
        } else if (type === 'video' && Number.isFinite(durationMs) && durationMs > 0) {
            durationEl.hidden = false;
            durationEl.textContent = '时长 ' + formatDuration(durationMs);
        }

        var editBtn = card.querySelector('[data-action="edit"]');
        var deleteBtn = card.querySelector('[data-action="delete"]');
        editBtn.setAttribute('aria-label', '编辑 ' + sender + ' 的' + meta.label + '礼物');
        deleteBtn.setAttribute('aria-label', '删除 ' + sender + ' 的' + meta.label + '礼物');
        editBtn.addEventListener('click', function () {
            if (state.busy) {
                return;
            }
            openGiftDialog(gift);
        });
        deleteBtn.addEventListener('click', function () {
            if (state.busy) {
                return;
            }
            handleDeleteGift(gift);
        });
        return card;
    }

    /* ---------------------------------------------------------------------- */
    /* Form errors and counters                                               */
    /* ---------------------------------------------------------------------- */

    function clearFormError(element) {
        if (!element) {
            return;
        }
        element.textContent = '';
        element.hidden = true;
    }

    function showFormError(element, message) {
        if (!element) {
            return;
        }
        element.textContent = message || '操作失败，请稍后重试。';
        element.hidden = false;
        var container = element.closest('.modal-body');
        if (container) {
            container.scrollTop = 0;
        }
        try {
            element.focus();
        } catch (error) {
            /* ignore */
        }
    }

    function updateEventNameCounter() {
        els.eventNameCount.textContent = els.eventName.value.length + ' / 16';
    }

    function updateCreateNameCounter() {
        els.createNameCount.textContent = els.createName.value.length + ' / 16';
    }

    function handleEventFormChanged() {
        if (!getSelectedEvent()) {
            return;
        }
        state.eventDirty = true;
        els.eventDirtyHint.hidden = false;
        updateEventNameCounter();
        clearFormError(els.eventFormError);
    }

    /* ---------------------------------------------------------------------- */
    /* Event actions                                                          */
    /* ---------------------------------------------------------------------- */

    async function handleRefresh() {
        if (state.busy) {
            return;
        }
        setBusy('refresh');
        try {
            await refreshFull({ preferredId: null, preserveDraft: false, reloadGifts: true });
        } catch (error) {
            showToast('刷新失败：' + getErrorMessage(error), 'error');
        } finally {
            setBusy(null);
        }
    }

    async function handleEventSave(event) {
        if (event) {
            event.preventDefault();
        }
        if (state.busy) {
            return;
        }
        var current = getSelectedEvent();
        if (!current) {
            return;
        }
        clearFormError(els.eventFormError);

        var name = els.eventName.value.trim();
        if (!name) {
            showFormError(els.eventFormError, '请填写宴会名称。');
            els.eventName.focus();
            return;
        }
        if (name.length > 16) {
            showFormError(els.eventFormError, '宴会名称最多 16 个字。');
            els.eventName.focus();
            return;
        }
        var theme = els.eventTheme.value;
        if (!theme) {
            showFormError(els.eventFormError, '请选择宴会主题。');
            els.eventTheme.focus();
            return;
        }

        var prepareStart = parseDateTimeInput(els.eventPrepareStart.value);
        var prepareEnd = parseDateTimeInput(els.eventPrepareEnd.value);
        var timeError = validateEventTimes(prepareStart, prepareEnd);
        if (timeError) {
            showFormError(els.eventFormError, timeError);
            els.eventPrepareEnd.focus();
            return;
        }

        var params = {
            id: current.id,
            name: name,
            theme: theme,
            prepareStart: prepareStart,
            prepareEnd: prepareEnd,
            unlockAt: parseDateTimeInput(els.eventUnlockAt.value)
        };

        setBusy('event-save');
        try {
            await apiRequest('/api/events/update', params, 'POST');
        } catch (error) {
            setBusy(null);
            showFormError(els.eventFormError, '保存失败：' + getErrorMessage(error));
            return;
        }

        state.eventDirty = false;
        els.eventDirtyHint.hidden = true;
        var refreshError = '';
        try {
            await refreshFull({
                preferredId: current.id,
                preserveDraft: false,
                reloadGifts: false
            });
        } catch (error) {
            refreshError = getErrorMessage(error);
        }
        setBusy(null);
        if (refreshError) {
            showToast('宴会已保存，但刷新数据失败：' + refreshError + '。请点击刷新。', 'error');
        } else {
            showToast('宴会信息已保存。', 'success');
        }
    }

    async function handleEventActivate() {
        if (state.busy) {
            return;
        }
        var current = getSelectedEvent();
        if (!current || eventIsCurrent(current)) {
            return;
        }
        setBusy('event-activate');
        try {
            await apiRequest('/api/events/activate', { id: current.id }, 'POST');
        } catch (error) {
            setBusy(null);
            showToast('设为当前宴会失败：' + getErrorMessage(error), 'error');
            return;
        }

        var refreshError = '';
        try {
            await refreshFull({
                preferredId: current.id,
                preserveDraft: true,
                reloadGifts: false
            });
        } catch (error) {
            refreshError = getErrorMessage(error);
        }
        setBusy(null);
        showToast('已设为当前宴会；手机二维码需在电视上重新开启', 'success');
        if (refreshError) {
            showToast('宴会已切换，但刷新数据失败：' + refreshError + '。请点击刷新。', 'error');
        }
    }

    async function handleEventDelete() {
        if (state.busy) {
            return;
        }
        var current = getSelectedEvent();
        if (!current) {
            return;
        }
        var name = current.name || '未命名宴会';
        var confirmed = window.confirm(
            '确定删除宴会“' + name + '”吗？\n\n删除后该宴会的礼物和媒体也会一并删除，且无法恢复。'
        );
        if (!confirmed) {
            return;
        }

        setBusy('event-delete');
        try {
            await apiRequest('/api/events/delete', { id: current.id }, 'POST');
        } catch (error) {
            setBusy(null);
            showToast('删除宴会失败：' + getErrorMessage(error), 'error');
            return;
        }

        state.eventDirty = false;
        var deletedId = current.id;
        var refreshError = '';
        try {
            await refreshFull({ preferredId: null, preserveDraft: false, reloadGifts: true });
        } catch (error) {
            refreshError = getErrorMessage(error);
            if (state.data) {
                state.data.events = state.data.events.filter(function (item) {
                    return !sameId(item.id, deletedId);
                });
                if (sameId(state.selectedId, deletedId)) {
                    state.selectedId = chooseEventId(state.data, null, null);
                }
                renderAll({ preserveEventDraft: false });
            }
        }
        setBusy(null);
        if (refreshError) {
            showToast('宴会已删除，但刷新列表失败：' + refreshError + '。请点击刷新。', 'error');
        } else {
            showToast('宴会已删除。', 'success');
        }
    }

    /* ---------------------------------------------------------------------- */
    /* New event dialog                                                       */
    /* ---------------------------------------------------------------------- */

    function setEventSubmittingUi(submitting) {
        els.eventCreateFields.disabled = submitting;
        els.eventDialogClose.disabled = submitting;
        els.eventCancelBtn.disabled = submitting;
        els.eventCreateBtn.disabled = submitting;
        els.eventCreateLabel.textContent = submitting ? '创建中…' : '创建宴会';
        els.eventDialog.setAttribute('aria-busy', submitting ? 'true' : 'false');
    }

    function resetEventDialogAfterClose() {
        clearFormError(els.eventCreateError);
        if (state.eventSubmitting) {
            state.eventSubmitting = false;
            setEventSubmittingUi(false);
        }
    }

    function openEventDialog() {
        if (state.busy || !state.data) {
            return;
        }
        state.eventSubmitting = false;
        setEventSubmittingUi(false);
        clearFormError(els.eventCreateError);

        var defaultTheme = chooseDefaultThemeId();
        fillThemeSelect(els.createTheme, defaultTheme, null);
        fillCreateBgmOptions();

        els.createName.value = '圣诞礼物宴会';
        updateCreateNameCounter();
        var now = Date.now();
        els.createPrepareStart.value = formatDateForInput(now);
        var twoHoursLater = formatDateForInput(now + 2 * 60 * 60 * 1000);
        els.createPrepareEnd.value = twoHoursLater;
        els.createUnlockAt.value = twoHoursLater;
        els.createSetActive.checked = true;
        els.createBgm.value = '';

        openDialog(els.eventDialog);
        var body = els.eventDialog.querySelector('.modal-body');
        if (body) {
            body.scrollTop = 0;
        }
        window.setTimeout(function () {
            if (isDialogOpen(els.eventDialog)) {
                els.createName.focus();
                try {
                    els.createName.select();
                } catch (error) {
                    /* ignore */
                }
            }
        }, 30);
    }

    function showEventCreateError(message) {
        showFormError(els.eventCreateError, message);
    }

    function closeEventDialog() {
        if (state.eventSubmitting) {
            return;
        }
        closeDialog(els.eventDialog);
    }

    function handleEventDialogCancel(event) {
        if (state.eventSubmitting) {
            event.preventDefault();
        }
    }

    async function handleEventCreate(event) {
        if (event) {
            event.preventDefault();
        }
        if (state.eventSubmitting) {
            return;
        }
        clearFormError(els.eventCreateError);

        var name = els.createName.value.trim();
        if (!name) {
            showEventCreateError('请填写宴会名称。');
            els.createName.focus();
            return;
        }
        if (name.length > 16) {
            showEventCreateError('宴会名称最多 16 个字。');
            els.createName.focus();
            return;
        }
        var theme = els.createTheme.value;
        if (!theme) {
            showEventCreateError('请选择宴会主题。');
            els.createTheme.focus();
            return;
        }

        var prepareStart = parseDateTimeInput(els.createPrepareStart.value);
        var prepareEnd = parseDateTimeInput(els.createPrepareEnd.value);
        var timeError = validateEventTimes(prepareStart, prepareEnd);
        if (timeError) {
            showEventCreateError(timeError);
            els.createPrepareEnd.focus();
            return;
        }

        var params = {
            name: name,
            theme: theme,
            prepareStart: prepareStart,
            prepareEnd: prepareEnd,
            unlockAt: parseDateTimeInput(els.createUnlockAt.value),
            bgmSource: els.createBgm.value || ''
        };
        var setActiveWanted = els.createSetActive.checked;

        state.eventSubmitting = true;
        setEventSubmittingUi(true);

        var createdId = null;
        try {
            var result = await apiRequest('/api/events/create', params, 'POST');
            if (result.id === null || result.id === undefined) {
                throw new Error('服务器没有返回新宴会编号。');
            }
            createdId = result.id;
        } catch (error) {
            state.eventSubmitting = false;
            setEventSubmittingUi(false);
            showEventCreateError('创建失败：' + getErrorMessage(error));
            return;
        }

        var activationError = '';
        if (setActiveWanted) {
            try {
                await apiRequest('/api/events/activate', { id: createdId }, 'POST');
            } catch (error) {
                activationError = getErrorMessage(error);
            }
        }

        state.eventSubmitting = false;
        setEventSubmittingUi(false);
        setBusy('event-create');
        closeDialog(els.eventDialog);

        var refreshError = '';
        try {
            await refreshFull({
                preferredId: createdId,
                preserveDraft: false,
                reloadGifts: true
            });
        } catch (error) {
            refreshError = getErrorMessage(error);
        }
        setBusy(null);

        if (activationError) {
            showToast(
                '宴会已创建，但设为当前失败：' + activationError + '。请稍后在宴会详情中手动设为当前。',
                'error'
            );
        }
        if (refreshError) {
            showToast('宴会已创建，但刷新列表失败：' + refreshError + '。请点击刷新。', 'error');
        }
        if (!activationError && !refreshError) {
            if (setActiveWanted) {
                showToast('宴会已创建，并已设为当前宴会。', 'success');
            } else {
                showToast('宴会已创建。', 'success');
            }
        }
    }

    /* ---------------------------------------------------------------------- */
    /* Gift dialog                                                            */
    /* ---------------------------------------------------------------------- */

    function setGiftFileInfo(text, isError) {
        els.giftFileInfo.textContent = text || '';
        els.giftFileInfo.classList.toggle('is-error', Boolean(isError));
    }

    function setGiftFileLabel(type) {
        var meta = MEDIA_META[type];
        els.giftFileLabel.textContent = meta ? '选择' + meta.fileLabel : '选择文件';
    }

    function showGiftProgress(percent, text) {
        els.giftSubmitProgress.hidden = false;
        if (percent === null) {
            els.giftProgress.removeAttribute('value');
        } else {
            els.giftProgress.value = Math.max(0, Math.min(100, percent));
        }
        els.giftProgressText.textContent = text || '';
    }

    function hideGiftProgress() {
        els.giftSubmitProgress.hidden = true;
        els.giftProgress.value = 0;
        els.giftProgressText.textContent = '';
    }

    function updateGiftTypeUi() {
        var type = els.giftType.value;
        var original = state.giftEditing;
        var originalIsMedia = Boolean(original && isMediaType(original.type));
        var media = isMediaType(type);

        els.giftFile.value = '';
        setGiftFileInfo('', false);
        els.giftMediaField.hidden = !media;
        if (!media) {
            return;
        }

        var meta = MEDIA_META[type];
        els.giftFile.setAttribute('accept', meta.accept);
        setGiftFileLabel(type);

        var hint;
        if (original && originalIsMedia) {
            if (original.type === type) {
                hint = '可选。不选择新文件时，只更新发送者、祝福语和包装。';
            } else {
                hint = '必选。切换礼物类型需要选择新的' + meta.label + '文件。';
            }
        } else if (original) {
            hint = '必选。切换为' + meta.label + '礼物需要选择文件。';
        } else {
            hint = '必选。';
        }
        hint += '支持 ' + meta.formatText + '，最大 ' + meta.limitText + '。';
        els.giftFileHint.textContent = hint;

        if (original && originalIsMedia) {
            var originalMeta = getTypeMeta(original.type);
            var mime = original.mime ? '（' + original.mime + '）' : '';
            els.giftCurrentMedia.hidden = false;
            els.giftCurrentMediaText.textContent = '当前媒体：' + originalMeta.label + mime + '。';
        } else {
            els.giftCurrentMedia.hidden = true;
            els.giftCurrentMediaText.textContent = '';
        }
    }

    function updateGiftSubmitLabel() {
        if (state.giftSubmitting) {
            return;
        }
        els.giftSubmitLabel.textContent = state.giftEditing ? '保存修改' : '添加礼物';
    }

    function setGiftSubmittingUi(submitting, mode) {
        els.giftFields.disabled = submitting;
        els.giftDialogClose.disabled = submitting;
        els.giftCancelBtn.disabled = submitting;
        els.giftSubmitBtn.disabled = submitting;
        els.giftDialog.setAttribute('aria-busy', submitting ? 'true' : 'false');
        if (submitting) {
            els.giftSubmitLabel.textContent = mode === 'upload' ? '上传中…' : '保存中…';
        } else {
            els.giftSubmitLabel.textContent = state.giftEditing ? '保存修改' : '添加礼物';
        }
    }

    function resetGiftDialogAfterClose() {
        if (state.giftSubmitting) {
            state.giftSubmitting = false;
        }
        state.giftEditing = null;
        els.giftFields.disabled = false;
        els.giftDialogClose.disabled = false;
        els.giftCancelBtn.disabled = false;
        els.giftSubmitBtn.disabled = false;
        els.giftDialog.setAttribute('aria-busy', 'false');
        hideGiftProgress();
        clearFormError(els.giftFormError);
        els.giftSubmitLabel.textContent = '添加礼物';
    }

    function populateGiftWrapOptions(event, gift) {
        clearNode(els.giftWrap);
        var wraps = getWrapsForTheme(event.theme);
        var desired = gift && gift.wrapId !== null && gift.wrapId !== undefined ? String(gift.wrapId) : '';
        var found = false;
        for (var i = 0; i < wraps.length; i++) {
            var wrap = wraps[i];
            if (!wrap || wrap.id === null || wrap.id === undefined || wrap.id === '') {
                continue;
            }
            appendOption(els.giftWrap, String(wrap.id), wrap.name || String(wrap.id), false);
            if (desired && sameId(wrap.id, desired)) {
                found = true;
            }
        }
        if (desired && !found) {
            var fallbackLabel = (gift && gift.wrapName) ? String(gift.wrapName) : desired;
            appendOption(els.giftWrap, desired, fallbackLabel, false);
            found = true;
        }
        if (!els.giftWrap.options.length) {
            appendOption(els.giftWrap, '', '默认包装', false);
            els.giftWrap.value = '';
            return;
        }
        if (desired && found) {
            els.giftWrap.value = desired;
        } else {
            els.giftWrap.selectedIndex = 0;
        }
    }

    function openGiftDialog(gift) {
        if (state.busy || !state.data) {
            return;
        }
        var event = getSelectedEvent();
        if (!event) {
            return;
        }

        state.giftEditing = gift || null;
        state.giftSubmitting = false;
        clearFormError(els.giftFormError);
        hideGiftProgress();
        setGiftSubmittingUi(false, '');
        setGiftFileInfo('', false);

        var isEdit = Boolean(gift);
        els.giftDialogTitle.textContent = isEdit ? '编辑礼物' : '添加礼物';
        els.giftDialogEyebrow.textContent = isEdit ? 'EDIT GIFT' : 'NEW GIFT';
        if (isEdit) {
            els.giftDialogSubtitle.textContent = '修改这份礼物的信息，也可以更换礼物类型或媒体文件。';
        } else {
            els.giftDialogSubtitle.textContent = '为“' + (event.name || '当前宴会') + '”添加一份礼物。';
        }

        var type = gift && TYPE_META[gift.type] ? gift.type : 'text';
        els.giftType.value = type;
        els.giftSender.value = gift && gift.sender ? String(gift.sender) : '';
        els.giftMessage.value = gift && gift.message ? String(gift.message) : '';
        populateGiftWrapOptions(event, gift);
        updateGiftTypeUi();
        updateGiftSubmitLabel();

        openDialog(els.giftDialog);
        if (els.giftDialogBody) {
            els.giftDialogBody.scrollTop = 0;
        }
        window.setTimeout(function () {
            if (isDialogOpen(els.giftDialog)) {
                els.giftSender.focus();
                try {
                    els.giftSender.select();
                } catch (error) {
                    /* ignore */
                }
            }
        }, 30);
    }

    function closeGiftDialogByUser() {
        if (state.giftSubmitting) {
            return;
        }
        closeDialog(els.giftDialog);
    }

    function handleGiftDialogCancel(event) {
        if (state.giftSubmitting) {
            event.preventDefault();
        }
    }

    function handleGiftTypeChange() {
        clearFormError(els.giftFormError);
        updateGiftTypeUi();
        updateGiftSubmitLabel();
    }

    function validateGiftFile(file, type) {
        var meta = MEDIA_META[type];
        if (!meta) {
            return '不支持的礼物类型。';
        }
        if (!file) {
            return '请选择要上传的' + meta.fileLabel + '。';
        }
        if (file.size > meta.limitBytes) {
            return meta.label + '不能超过 ' + meta.limitText + '（当前文件 ' + formatBytes(file.size) + '）。';
        }
        return '';
    }

    function handleGiftFileChange() {
        var type = els.giftType.value;
        if (!isMediaType(type)) {
            els.giftFile.value = '';
            setGiftFileInfo('', false);
            return;
        }
        var files = els.giftFile.files;
        var file = files && files.length ? files[0] : null;
        if (!file) {
            setGiftFileInfo('', false);
            return;
        }
        var error = validateGiftFile(file, type);
        if (error) {
            els.giftFile.value = '';
            setGiftFileInfo(error, true);
            return;
        }
        setGiftFileInfo('已选择：' + file.name + ' · ' + formatBytes(file.size), false);
        clearFormError(els.giftFormError);
    }

    function readAudioDurationMs(file) {
        return new Promise(function (resolve) {
            var objectUrl = '';
            var audio = document.createElement('audio');
            var finished = false;
            var timer = null;

            function finish(value) {
                if (finished) {
                    return;
                }
                finished = true;
                if (timer) {
                    window.clearTimeout(timer);
                }
                audio.removeAttribute('src');
                try {
                    audio.load();
                } catch (error) {
                    /* ignore */
                }
                if (objectUrl) {
                    try {
                        window.URL.revokeObjectURL(objectUrl);
                    } catch (error) {
                        /* ignore */
                    }
                }
                resolve(value);
            }

            try {
                objectUrl = window.URL.createObjectURL(file);
            } catch (error) {
                resolve(0);
                return;
            }
            timer = window.setTimeout(function () {
                finish(0);
            }, 5000);
            audio.preload = 'metadata';
            audio.addEventListener('loadedmetadata', function () {
                var seconds = audio.duration;
                finish(Number.isFinite(seconds) && seconds > 0 ? Math.round(seconds * 1000) : 0);
            });
            audio.addEventListener('error', function () {
                finish(0);
            });
            audio.setAttribute('src', objectUrl);
        });
    }

    async function finishGiftMutation(eventId, successMessage) {
        setBusy('gift-action');
        state.giftSubmitting = false;
        setGiftSubmittingUi(false, '');
        hideGiftProgress();
        closeDialog(els.giftDialog);

        var refreshError = '';
        try {
            await refreshFull({
                preferredId: eventId,
                preserveDraft: true,
                reloadGifts: true
            });
        } catch (error) {
            refreshError = getErrorMessage(error);
        }
        setBusy(null);
        if (refreshError) {
            showToast('礼物已保存，但刷新数据失败：' + refreshError + '。请点击刷新。', 'error');
        } else {
            showToast(successMessage, 'success');
        }
    }

    async function handleGiftSubmit(event) {
        if (event) {
            event.preventDefault();
        }
        if (state.giftSubmitting) {
            return;
        }
        var current = getSelectedEvent();
        if (!current) {
            return;
        }
        clearFormError(els.giftFormError);

        var type = els.giftType.value;
        if (!TYPE_META[type]) {
            showFormError(els.giftFormError, '请选择有效的礼物类型。');
            return;
        }
        var sender = els.giftSender.value.trim();
        var message = els.giftMessage.value.trim();
        var wrap = els.giftWrap.value;
        var original = state.giftEditing;
        var editingId = original ? original.id : 0;
        var originalType = original && original.type ? String(original.type) : '';
        var originalIsMedia = isMediaType(originalType);
        var files = els.giftFile.files;
        var file = files && files.length ? files[0] : null;
        var plan = '';

        if (type === 'text' && !message) {
            showFormError(els.giftFormError, '文字礼物需要填写祝福语。');
            els.giftMessage.focus();
            return;
        }

        if (isTextType(type)) {
            plan = 'save';
        } else {
            if (!file) {
                if (originalIsMedia && type === originalType) {
                    plan = 'update';
                } else {
                    var messageForFile;
                    if (!original) {
                        messageForFile = '请选择要上传的' + MEDIA_META[type].fileLabel + '。';
                    } else if (!originalIsMedia) {
                        messageForFile = '切换为' + TYPE_META[type].label + '礼物需要选择文件。';
                    } else {
                        messageForFile = '切换礼物类型需要选择新的' + MEDIA_META[type].fileLabel + '。';
                    }
                    showFormError(els.giftFormError, messageForFile);
                    return;
                }
            } else {
                var fileError = validateGiftFile(file, type);
                if (fileError) {
                    showFormError(els.giftFormError, fileError);
                    return;
                }
                plan = 'upload';
            }
        }

        state.giftSubmitting = true;
        var successMessage = original ? '礼物已更新。' : '礼物已添加。';

        if (plan === 'upload') {
            setGiftSubmittingUi(true, 'upload');
            showGiftProgress(0, '正在准备上传…');
            var uploadError = '';
            try {
                var durationMs = 0;
                if (type === 'audio') {
                    els.giftProgressText.textContent = '正在读取音频时长…';
                    durationMs = await readAudioDurationMs(file);
                }
                if (!state.giftSubmitting) {
                    return;
                }
                els.giftProgressText.textContent = '开始上传…';
                await uploadBinary(
                    '/api/gifts/upload',
                    {
                        eventId: current.id,
                        id: editingId,
                        type: type,
                        sender: sender,
                        message: message,
                        wrap: wrap,
                        durationMs: durationMs
                    },
                    file,
                    function (percent) {
                        if (!state.giftSubmitting) {
                            return;
                        }
                        if (percent === null) {
                            showGiftProgress(null, '正在上传…');
                        } else {
                            showGiftProgress(percent, '正在上传 ' + percent + '%');
                        }
                    }
                );
                successMessage = '礼物已上传并保存。';
            } catch (error) {
                uploadError = getErrorMessage(error);
            }

            if (uploadError) {
                state.giftSubmitting = false;
                setGiftSubmittingUi(false, '');
                hideGiftProgress();
                showFormError(els.giftFormError, '上传失败：' + uploadError);
                return;
            }
            await finishGiftMutation(current.id, successMessage);
            return;
        }

        setGiftSubmittingUi(true, 'save');
        var saveError = '';
        try {
            if (plan === 'save') {
                await apiRequest('/api/gifts/save', {
                    id: editingId,
                    eventId: current.id,
                    type: type,
                    sender: sender,
                    message: message,
                    wrap: wrap
                }, 'POST');
            } else {
                await apiRequest('/api/gifts/update', {
                    id: editingId,
                    sender: sender,
                    message: message,
                    wrap: wrap
                }, 'POST');
            }
        } catch (error) {
            saveError = getErrorMessage(error);
        }

        if (saveError) {
            state.giftSubmitting = false;
            setGiftSubmittingUi(false, '');
            showFormError(
                els.giftFormError,
                (plan === 'save' ? '保存失败：' : '更新失败：') + saveError
            );
            return;
        }
        await finishGiftMutation(current.id, successMessage);
    }

    async function handleDeleteGift(gift) {
        if (state.busy) {
            return;
        }
        var sender = gift && gift.sender && String(gift.sender).trim() ? String(gift.sender).trim() : '匿名朋友';
        var meta = getTypeMeta(gift && gift.type);
        var confirmed = window.confirm(
            '确定删除' + sender + '的' + meta.label + '礼物吗？\n\n' +
            '删除后无法恢复，礼物对应的媒体文件（如有）也会一并删除。'
        );
        if (!confirmed) {
            return;
        }

        setBusy('gift-delete');
        try {
            await apiRequest('/api/gifts/delete', { id: gift.id }, 'POST');
        } catch (error) {
            setBusy(null);
            showToast('删除礼物失败：' + getErrorMessage(error), 'error');
            return;
        }

        var eventId = state.selectedId;
        var refreshError = '';
        try {
            await refreshFull({ preferredId: eventId, preserveDraft: true, reloadGifts: true });
        } catch (error) {
            refreshError = getErrorMessage(error);
        }
        setBusy(null);
        if (refreshError) {
            showToast('礼物已删除，但刷新数据失败：' + refreshError + '。请点击刷新。', 'error');
        } else {
            showToast('礼物已删除。', 'success');
        }
    }

    /* ---------------------------------------------------------------------- */
    /* Background music actions                                               */
    /* ---------------------------------------------------------------------- */

    function handlePresetSelectChange() {
        updatePresetPreview();
        syncBusyState();
    }

    async function handleApplyPreset() {
        if (state.busy) {
            return;
        }
        var current = getSelectedEvent();
        if (!current) {
            return;
        }
        var value = els.presetSelect.value;
        if (value === PLACEHOLDER_VALUE) {
            return;
        }

        var presetId = '';
        if (value !== '') {
            var preset = findPresetById(value);
            if (!preset) {
                showToast('所选预置音乐不可用，请重新选择。', 'error');
                return;
            }
            presetId = String(preset.id);
        }

        setBusy('music-apply');
        try {
            await apiRequest('/api/music/select', {
                eventId: current.id,
                preset: presetId
            }, 'POST');
        } catch (error) {
            setBusy(null);
            showToast('应用背景音乐失败：' + getErrorMessage(error), 'error');
            return;
        }

        var refreshError = '';
        try {
            await refreshFull({
                preferredId: current.id,
                preserveDraft: true,
                reloadGifts: false
            });
        } catch (error) {
            refreshError = getErrorMessage(error);
        }
        setBusy(null);
        if (refreshError) {
            showToast('背景音乐已切换，但刷新数据失败：' + refreshError + '。请点击刷新。', 'error');
        } else if (presetId) {
            showToast('已应用预置背景音乐。', 'success');
        } else {
            showToast('已关闭该宴会的背景音乐。', 'success');
        }
    }

    function setBgmFileInfo(text, isError) {
        els.bgmFileInfo.textContent = text || '';
        els.bgmFileInfo.classList.toggle('is-error', Boolean(isError));
    }

    function resetMusicUploadInput() {
        if (!els.bgmFile) {
            return;
        }
        els.bgmFile.value = '';
        setBgmFileInfo('', false);
    }

    function validateMusicFile(file) {
        if (!file) {
            return '请选择要上传的音频文件。';
        }
        if (!MUSIC_EXTENSION_RE.test(file.name || '')) {
            return '仅支持 MP3 / M4A / AAC / WAV / OGG / FLAC / WebM / AMR / 3GP 格式的音频文件。';
        }
        if (file.size > MUSIC_LIMIT_BYTES) {
            return '背景音乐不能超过 50MB（当前文件 ' + formatBytes(file.size) + '）。';
        }
        return '';
    }

    function handleBgmFileChange() {
        var files = els.bgmFile.files;
        var file = files && files.length ? files[0] : null;
        if (!file) {
            setBgmFileInfo('', false);
            return;
        }
        var error = validateMusicFile(file);
        if (error) {
            els.bgmFile.value = '';
            setBgmFileInfo('', false);
            showToast(error, 'error');
            return;
        }
        setBgmFileInfo('已选择：' + file.name + ' · ' + formatBytes(file.size), false);
    }

    function showMusicProgress(percent, text) {
        els.bgmProgress.hidden = false;
        if (percent === null) {
            els.bgmProgress.removeAttribute('value');
        } else {
            els.bgmProgress.value = Math.max(0, Math.min(100, percent));
        }
        els.bgmProgressText.hidden = false;
        els.bgmProgressText.textContent = text || '';
    }

    function hideMusicProgress() {
        els.bgmProgress.hidden = true;
        els.bgmProgress.value = 0;
        els.bgmProgressText.hidden = true;
        els.bgmProgressText.textContent = '';
    }

    async function handleBgmUpload() {
        if (state.busy) {
            return;
        }
        var current = getSelectedEvent();
        if (!current) {
            return;
        }
        var files = els.bgmFile.files;
        var file = files && files.length ? files[0] : null;
        var error = validateMusicFile(file);
        if (error) {
            showToast(error, 'error');
            els.bgmFile.focus();
            return;
        }

        setBusy('music-upload');
        showMusicProgress(0, '正在准备上传…');
        var uploadSucceeded = false;
        var refreshError = '';

        try {
            await uploadBinary(
                '/api/music/upload',
                { eventId: current.id, name: file.name },
                file,
                function (percent) {
                    if (percent === null) {
                        showMusicProgress(null, '正在上传…');
                    } else {
                        showMusicProgress(percent, '正在上传 ' + percent + '%');
                    }
                }
            );
            uploadSucceeded = true;
            els.bgmFile.value = '';
            setBgmFileInfo('', false);
            showMusicProgress(100, '上传完成，正在刷新页面数据…');
            await refreshFull({
                preferredId: current.id,
                preserveDraft: true,
                reloadGifts: false
            });
        } catch (uploadError) {
            if (uploadSucceeded) {
                refreshError = getErrorMessage(uploadError);
            } else {
                hideMusicProgress();
                setBusy(null);
                showToast('背景音乐上传失败：' + getErrorMessage(uploadError), 'error');
                return;
            }
        }

        hideMusicProgress();
        setBusy(null);
        if (refreshError) {
            showToast('背景音乐已上传，但刷新数据失败：' + refreshError + '。请点击刷新。', 'error');
        } else {
            showToast('背景音乐已上传，并设为当前宴会的背景音乐。', 'success');
        }
    }

    /* ---------------------------------------------------------------------- */
    /* Boot and wiring                                                        */
    /* ---------------------------------------------------------------------- */

    function showBootLoading() {
        els.bootLoading.hidden = false;
        els.bootError.hidden = true;
        els.bootRetry.disabled = true;
    }

    function showBootError(message) {
        els.bootLoading.hidden = true;
        els.bootError.hidden = false;
        els.bootErrorMessage.textContent = message || '无法连接电视管理服务。';
        els.bootRetry.disabled = false;
    }

    async function boot() {
        if (booting) {
            return;
        }
        booting = true;
        showBootLoading();
        try {
            var data = await apiRequest('/api/state', null, 'GET');
            commitState(data, { preferredId: null, preserveDraft: false });
            els.appShell.hidden = false;
            els.bootScreen.hidden = true;
            if (state.selectedId !== null) {
                loadGifts(state.selectedId);
            }
        } catch (error) {
            showBootError(getErrorMessage(error));
        } finally {
            booting = false;
        }
    }

    function bindEvents() {
        els.bootRetry.addEventListener('click', function () {
            boot();
        });
        els.refreshBtn.addEventListener('click', handleRefresh);
        els.newEventBtn.addEventListener('click', openEventDialog);
        els.emptyNewEventBtn.addEventListener('click', openEventDialog);
        els.eventForm.addEventListener('submit', handleEventSave);
        els.eventForm.addEventListener('input', handleEventFormChanged);
        els.eventForm.addEventListener('change', handleEventFormChanged);
        els.activateBtn.addEventListener('click', handleEventActivate);
        els.deleteEventBtn.addEventListener('click', handleEventDelete);
        els.addGiftBtn.addEventListener('click', function () {
            openGiftDialog(null);
        });

        els.presetSelect.addEventListener('change', handlePresetSelectChange);
        els.applyPresetBtn.addEventListener('click', handleApplyPreset);
        els.bgmFile.addEventListener('change', handleBgmFileChange);
        els.bgmUploadBtn.addEventListener('click', handleBgmUpload);

        els.createName.addEventListener('input', updateCreateNameCounter);
        els.eventCreateForm.addEventListener('submit', handleEventCreate);
        els.eventDialogClose.addEventListener('click', closeEventDialog);
        els.eventCancelBtn.addEventListener('click', closeEventDialog);
        els.eventDialog.addEventListener('cancel', handleEventDialogCancel);
        els.eventDialog.addEventListener('close', function () {
            handleDialogClosed(els.eventDialog);
        });

        els.giftDialogClose.addEventListener('click', closeGiftDialogByUser);
        els.giftCancelBtn.addEventListener('click', closeGiftDialogByUser);
        els.giftForm.addEventListener('submit', handleGiftSubmit);
        els.giftType.addEventListener('change', handleGiftTypeChange);
        els.giftFile.addEventListener('change', handleGiftFileChange);
        els.giftDialog.addEventListener('cancel', handleGiftDialogCancel);
        els.giftDialog.addEventListener('close', function () {
            handleDialogClosed(els.giftDialog);
        });

        document.addEventListener('keydown', handleGlobalKeydown);
    }

    function cacheElements() {
        var ids = [
            'bootScreen', 'bootLoading', 'bootError', 'bootErrorMessage', 'bootRetry', 'appShell',
            'refreshBtn', 'refreshLabel', 'guestLink', 'guestEmpty', 'guestHint',
            'topChannelPill', 'topChannelText', 'topChannelHint', 'adminPort', 'updatedHint',
            'eventCount', 'newEventBtn', 'eventList', 'noEventPanel', 'emptyNewEventBtn',
            'eventWorkspace', 'selectedEventTitle', 'selectedCurrentBadge', 'selectedTimeBadge',
            'selectedChannelLine', 'selectedChannelText', 'eventForm', 'eventFormError',
            'eventName', 'eventNameCount', 'eventTheme', 'eventPrepareStart', 'eventPrepareEnd',
            'eventUnlockAt', 'saveEventBtn', 'saveEventLabel', 'activateBtn', 'activateEventLabel',
            'eventDirtyHint', 'deleteEventBtn', 'deleteEventLabel', 'giftCount', 'addGiftBtn',
            'giftArea', 'bgmCurrentName', 'bgmNowHint', 'customBgmPlayer', 'customBgmAudio',
            'presetSelect', 'applyPresetBtn', 'applyPresetLabel', 'presetPreviewHint',
            'presetPreviewAudio', 'bgmFile', 'bgmFileInfo', 'bgmProgress', 'bgmProgressText',
            'bgmUploadBtn', 'bgmUploadLabel', 'eventDialog', 'eventCreateForm', 'eventDialogClose',
            'eventCreateError', 'eventCreateFields', 'createName', 'createNameCount', 'createTheme',
            'createPrepareStart', 'createPrepareEnd', 'createUnlockAt', 'createBgm', 'createSetActive',
            'eventCancelBtn', 'eventCreateBtn', 'eventCreateLabel', 'giftDialog', 'giftForm',
            'giftDialogTitle', 'giftDialogEyebrow', 'giftDialogSubtitle', 'giftDialogClose',
            'giftDialogBody', 'giftFormError', 'giftFields', 'giftType', 'giftWrap', 'giftSender',
            'giftMessage', 'giftMediaField', 'giftFileLabel', 'giftFile', 'giftFileHint',
            'giftFileInfo', 'giftCurrentMedia', 'giftCurrentMediaText', 'giftSubmitProgress',
            'giftProgress', 'giftProgressText', 'giftCancelBtn', 'giftSubmitBtn', 'giftSubmitLabel',
            'toastRegion'
        ];
        for (var i = 0; i < ids.length; i++) {
            els[ids[i]] = byId(ids[i]);
        }
        els.eventCardTemplate = byId('eventCardTemplate');
        els.giftCardTemplate = byId('giftCardTemplate');
    }

    function init() {
        cacheElements();
        bindEvents();
        boot();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
