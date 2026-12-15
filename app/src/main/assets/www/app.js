(function () {
    'use strict';

    var $ = function (id) {
        return document.getElementById(id);
    };
    var LABELS = {image: '图片', video: '视频', audio: '语音'};
    var LIMITS = {
        image: 20 * 1024 * 1024,
        audio: 80 * 1024 * 1024,
        video: 300 * 1024 * 1024
    };
    var FALLBACK_WRAPS = [
        {id: 'classic', name: '经典红金', box: '#C62828', lid: '#E53935', ribbon: '#FFD54F', pattern: 'dots'},
        {id: 'forest', name: '松林绿', box: '#1B5E20', lid: '#2E7D32', ribbon: '#FFD54F', pattern: 'stars'},
        {id: 'snow', name: '初雪', box: '#CFD8DC', lid: '#ECEFF1', ribbon: '#D32F2F', pattern: 'plain'},
        {id: 'midnight', name: '午夜蓝', box: '#1A237E', lid: '#283593', ribbon: '#B0BEC5', pattern: 'stars'},
        {id: 'berry', name: '莓果粉', box: '#AD1457', lid: '#D81B60', ribbon: '#FFF3E0', pattern: 'stripes'}
    ];
    var state = {
        status: null,
        timerOffset: 0,
        busy: false,
        recording: false,
        canRecord: false,
        wraps: FALLBACK_WRAPS.slice(),
        wrapsSignature: '',
        wrapId: 'classic',
        selected: {image: null, video: null, audio: null},
        recorder: null,
        recordStream: null,
        recordChunks: [],
        recordTimer: null,
        recordStart: 0,
        recordDuration: 0,
        holdActive: false,
        recordStarting: false,
        audioPreviewing: false,
        audioSending: false,
        audioPreviewTimer: null
    };
    var feedbackTimer = null;

    function pad2(value) {
        return (value < 10 ? '0' : '') + value;
    }

    function formatTime(timestamp) {
        var date = new Date(timestamp);
        return (date.getMonth() + 1) + '月' + date.getDate() + '日 '
            + pad2(date.getHours()) + ':' + pad2(date.getMinutes());
    }

    function formatDuration(millis) {
        var seconds = Math.max(0, Math.round((millis || 0) / 1000));
        return pad2(Math.floor(seconds / 60)) + ':' + pad2(seconds % 60);
    }

    function formatRemaining(millis) {
        if (millis < 0) {
            millis = 0;
        }
        var totalSeconds = Math.floor(millis / 1000);
        var hours = Math.floor(totalSeconds / 3600);
        var minutes = Math.floor((totalSeconds % 3600) / 60);
        var seconds = totalSeconds % 60;
        return pad2(hours) + ':' + pad2(minutes) + ':' + pad2(seconds);
    }

    function humanSize(bytes) {
        if (!bytes && bytes !== 0) {
            return '';
        }
        if (bytes < 1024) {
            return bytes + 'B';
        }
        if (bytes < 1024 * 1024) {
            return (bytes / 1024).toFixed(1) + 'KB';
        }
        return (bytes / 1024 / 1024).toFixed(1) + 'MB';
    }

    function serverNow() {
        return Date.now() + state.timerOffset;
    }

    function isOpenNow() {
        var s = state.status;
        if (!s || !s.ok || !s.active) {
            return false;
        }
        var now = serverNow();
        return now >= s.layoutStart && now < s.layoutEnd;
    }

    function feedback(text, kind) {
        var element = $('feedback');
        element.textContent = text || '';
        element.className = 'feedback' + (kind ? ' ' + kind : '');
        if (feedbackTimer) {
            clearTimeout(feedbackTimer);
            feedbackTimer = null;
        }
        if (kind === 'success' || kind === 'error') {
            feedbackTimer = setTimeout(function () {
                element.textContent = '';
                element.className = 'feedback';
            }, 5000);
        }
    }

    function ensureOpen() {
        var s = state.status;
        if (!s || !s.ok) {
            feedback('暂时连不上电视，请确认手机与电视连接同一个网络', 'error');
            return false;
        }
        var now = serverNow();
        if (!s.active) {
            feedback('礼物布置还没有开启', 'error');
            return false;
        }
        if (now < s.layoutStart) {
            feedback('还没到布置礼物的时间，请稍后再来', 'error');
            return false;
        }
        if (now >= s.layoutEnd) {
            feedback('布置礼物的时间已经结束', 'error');
            return false;
        }
        return true;
    }

    function renderConnectionLost() {
        var line = $('statusLine');
        line.textContent = '无法连接电视，请确认手机与电视在同一个网络';
        line.className = 'status closed';
        $('countdown').textContent = '';
        $('unlockLine').textContent = '';
    }

    function renderStatus() {
        var s = state.status;
        var line = $('statusLine');
        if (!s || !s.ok) {
            renderConnectionLost();
            return;
        }
        var now = serverNow();
        if (s.eventName) {
            $('eventTitle').textContent = s.eventName;
            document.title = s.eventName + ' · 送礼物';
        }
        if (!s.active) {
            if (s.layoutEnd > 0 && now >= s.layoutEnd) {
                line.textContent = '礼物布置已经结束';
                line.className = 'status closed';
                $('countdown').textContent = '布置截止：' + formatTime(s.layoutEnd);
            } else {
                line.textContent = '礼物布置还没有开启';
                line.className = 'status closed';
                $('countdown').textContent = '';
            }
        } else if (now < s.layoutStart) {
            line.textContent = '礼物布置即将开始';
            line.className = 'status';
            $('countdown').textContent = '将于 ' + formatTime(s.layoutStart) + ' 开始 · 还有 '
                + formatRemaining(s.layoutStart - now);
        } else if (now >= s.layoutEnd) {
            line.textContent = '礼物布置已经结束';
            line.className = 'status closed';
            $('countdown').textContent = '布置截止：' + formatTime(s.layoutEnd);
        } else {
            line.textContent = '礼物布置中';
            line.className = 'status open';
            $('countdown').textContent = '布置截止：' + formatTime(s.layoutEnd) + ' · 剩余 '
                + formatRemaining(s.layoutEnd - now);
        }
        if (s.unlockAt > 0) {
            $('unlockLine').textContent = now < s.unlockAt
                ? '礼物开启时间：' + formatTime(s.unlockAt)
                : '礼物已经可以开启啦';
        } else {
            $('unlockLine').textContent = '礼物开启时间：尚未设置';
        }
        $('bowCount').textContent = '已被膜拜 ' + (s.bowCount || 0) + ' 次';
    }

    function refreshStatus() {
        fetch('/api/status?ts=' + Date.now(), {cache: 'no-store'})
            .then(function (res) {
                return res.json();
            })
            .then(function (data) {
                state.status = data;
                state.timerOffset = (data.serverNow || Date.now()) - Date.now();
                if (data.wraps && Array.isArray(data.wraps)) {
                    applyWraps(data.wraps);
                }
                renderStatus();
                refreshControls();
            })
            .catch(function () {
                state.status = null;
                renderConnectionLost();
                refreshControls();
            });
    }

    function applyWraps(wraps) {
        if (!Array.isArray(wraps) || wraps.length === 0) {
            return;
        }
        var signature = JSON.stringify(wraps);
        if (signature === state.wrapsSignature) {
            return;
        }
        state.wrapsSignature = signature;
        state.wraps = wraps;
        var exists = wraps.some(function (style) {
            return style.id === state.wrapId;
        });
        if (!exists) {
            state.wrapId = wraps[0].id;
        }
        renderWraps();
    }

    function buildGiftPreview(style) {
        var mini = document.createElement('span');
        mini.className = 'gift-mini pattern-' + (style.pattern || 'plain');
        mini.style.setProperty('--box', style.box);
        mini.style.setProperty('--lid', style.lid);
        mini.style.setProperty('--ribbon', style.ribbon);
        ['mini-body', 'mini-lid', 'mini-ribbon-h', 'mini-ribbon-v', 'mini-bow'].forEach(function (name) {
            var part = document.createElement('span');
            part.className = name;
            mini.appendChild(part);
        });
        return mini;
    }

    function renderWraps() {
        var grid = $('wrapGrid');
        grid.textContent = '';
        state.wraps.forEach(function (style) {
            var button = document.createElement('button');
            button.type = 'button';
            button.className = 'wrap-option' + (style.id === state.wrapId ? ' selected' : '');
            button.setAttribute('role', 'radio');
            button.setAttribute('aria-checked', style.id === state.wrapId ? 'true' : 'false');
            button.dataset.wrap = style.id;
            button.appendChild(buildGiftPreview(style));
            var name = document.createElement('span');
            name.className = 'wrap-option-name';
            name.textContent = style.name;
            button.appendChild(name);
            button.addEventListener('click', function () {
                selectWrap(style.id);
            });
            grid.appendChild(button);
        });
        updateWrapName();
    }

    function updateWrapName() {
        var current = null;
        state.wraps.forEach(function (style) {
            if (style.id === state.wrapId) {
                current = style;
            }
        });
        $('wrapName').textContent = current ? current.name : '';
    }

    function selectWrap(id) {
        state.wrapId = id;
        var buttons = $('wrapGrid').querySelectorAll('.wrap-option');
        for (var i = 0; i < buttons.length; i++) {
            var on = buttons[i].dataset.wrap === id;
            buttons[i].classList.toggle('selected', on);
            buttons[i].setAttribute('aria-checked', on ? 'true' : 'false');
        }
        updateWrapName();
    }

    function setDisabled(id, disabled) {
        var element = $(id);
        if (element) {
            element.disabled = !!disabled;
        }
    }

    function refreshControls() {
        var open = isOpenNow();
        var base = open && !state.busy && !state.recording && !state.recordStarting;
        setDisabled('sendText', !base);
        setDisabled('sendImage', !base || !state.selected.image);
        setDisabled('sendVideo', !base || !state.selected.video);
        setDisabled('bowBtn', !base);
        setDisabled('btnImagePick', !base);
        setDisabled('btnVideoCapture', !base);
        setDisabled('btnVideoPick', !base);
        setDisabled('btnAudioRetry', state.busy);
        var recordButton = $('recordBtn');
        if (recordButton) {
            recordButton.disabled = !(state.recording || state.recordStarting || base);
        }
    }

    function validateFile(type, file) {
        if (!file) {
            return '请先选择' + LABELS[type];
        }
        if (file.size > LIMITS[type]) {
            return LABELS[type] + '太大了，最大 '
                + Math.round(LIMITS[type] / 1024 / 1024) + 'MB';
        }
        var name = (file.name || '').toLowerCase();
        var mime = (file.type || '').toLowerCase();
        if (type === 'image') {
            if (/\.(heic|heif)$/.test(name) || mime.indexOf('heic') >= 0) {
                return '暂不支持 HEIC 图片，请选择 JPG / PNG / GIF / WebP';
            }
            if (!mime.startsWith('image/') && !/\.(jpe?g|png|gif|webp)$/.test(name)) {
                return '请选择图片文件';
            }
            return null;
        }
        if (type === 'video') {
            if (/\.(mov|avi|wmv|flv|mkv)$/.test(name)) {
                return '请使用 MP4（H.264）或 WebM 视频';
            }
            if (!mime.startsWith('video/') && !/\.(mp4|webm|3gp)$/.test(name)) {
                return '请选择视频文件';
            }
            return null;
        }
        if (/\.(ape|wma)$/.test(name)) {
            return '暂不支持该音频格式，请使用 MP3 / M4A / AAC / WAV / OGG / FLAC';
        }
        if (!mime.startsWith('audio/')
            && !/\.(mp3|m4a|aac|wav|ogg|flac|webm|amr|3gp|3ga)$/.test(name)) {
            return '请选择音频文件';
        }
        return null;
    }

    function clearSelected(type) {
        var entry = state.selected[type];
        if (entry && entry.url) {
            URL.revokeObjectURL(entry.url);
        }
        state.selected[type] = null;
        if (type === 'audio') {
            clearVoicePreviewTimer();
            var player = $('audioPreview');
            if (player) {
                player.onended = null;
                player.onloadedmetadata = null;
                player.onerror = null;
                player.pause();
                player.removeAttribute('src');
                player.load();
            }
            state.audioPreviewing = false;
            var retry = $('btnAudioRetry');
            if (retry) {
                retry.hidden = true;
            }
        }
        updateSelectedUi(type);
        refreshControls();
    }

    function updateAudioLabel() {
        var label = $('audioLabel');
        if (!label) {
            return;
        }
        var entry = state.selected.audio;
        if (!entry) {
            label.textContent = '';
            return;
        }
        label.textContent = entry.durationMs > 0
            ? ('语音消息 ' + formatDuration(entry.durationMs) + ' · ' + humanSize(entry.size))
            : (entry.name + ' · ' + humanSize(entry.size));
    }

    function setSelected(type, blob, name, mime, durationMs) {
        if (type === 'audio' && state.recording) {
            return;
        }
        clearSelected(type);
        if (!blob) {
            return;
        }
        state.selected[type] = {
            blob: blob,
            name: name || (type + '_' + Date.now()),
            type: mime || blob.type || '',
            size: blob.size || 0,
            durationMs: durationMs || 0,
            url: URL.createObjectURL(blob)
        };
        updateSelectedUi(type);
        refreshControls();
    }

    function updateSelectedUi(type) {
        var entry = state.selected[type];
        if (type === 'audio') {
            var box = $('audioSelected');
            var player = $('audioPreview');
            if (!entry) {
                box.hidden = true;
                updateAudioLabel();
                player.pause();
                player.removeAttribute('src');
                player.load();
                return;
            }
            updateAudioLabel();
            player.src = entry.url;
            box.hidden = false;
            return;
        }
        var selectedBox = $(type + 'Selected');
        if (!selectedBox) {
            return;
        }
        if (!entry) {
            selectedBox.hidden = true;
            selectedBox.textContent = '';
            return;
        }
        selectedBox.textContent = entry.name + ' · ' + humanSize(entry.size);
        selectedBox.hidden = false;
    }

    function handleFileInput(input, type) {
        var file = input.files && input.files[0];
        input.value = '';
        if (!file) {
            return;
        }
        var validation = validateFile(type, file);
        if (validation) {
            feedback(validation, 'error');
            return;
        }
        setSelected(type, file, file.name, file.type, 0);
        feedback(LABELS[type] + '已选好，记得挑选包装后送出', 'info');
    }

    function request(url, options) {
        var merged = Object.assign({cache: 'no-store'}, options || {});
        return fetch(url, merged)
            .then(function (res) {
                return res.text().then(function (text) {
                    var data = {};
                    try {
                        data = text ? JSON.parse(text) : {};
                    } catch (e) {
                        data = {};
                    }
                    if (!res.ok) {
                        throw new Error(data.message || '请求失败，请重试');
                    }
                    return data;
                });
            })
            .catch(function (error) {
                if (error && error.message) {
                    throw error;
                }
                throw new Error('连接不上电视，请确认手机与电视在同一个网络');
            });
    }

    function upload(type, selected, onProgress) {
        return new Promise(function (resolve, reject) {
            var query = new URLSearchParams({
                type: type,
                sender: senderValue(),
                wrap: state.wrapId,
                durationMs: String(selected.durationMs || 0)
            });
            var xhr = new XMLHttpRequest();
            xhr.open('POST', '/api/upload?' + query.toString());
            xhr.setRequestHeader('Content-Type', selected.type || 'application/octet-stream');
            xhr.timeout = 10 * 60 * 1000;
            xhr.upload.onprogress = function (event) {
                if (event.lengthComputable && onProgress) {
                    onProgress(event.loaded / event.total);
                }
            };
            xhr.onload = function () {
                var data = {};
                try {
                    data = xhr.responseText ? JSON.parse(xhr.responseText) : {};
                } catch (e) {
                    data = {};
                }
                if (xhr.status >= 200 && xhr.status < 300) {
                    resolve(data);
                } else {
                    reject(new Error(data.message || '上传失败，请重试'));
                }
            };
            xhr.onerror = function () {
                reject(new Error('网络连接中断，请确认手机与电视在同一个网络'));
            };
            xhr.ontimeout = function () {
                reject(new Error('上传超时，请检查网络后重试'));
            };
            xhr.send(selected.blob);
        });
    }

    function senderValue() {
        return ($('sender').value || '').trim();
    }

    function switchTab(name) {
        var tabs = document.querySelectorAll('.tab');
        for (var i = 0; i < tabs.length; i++) {
            var active = tabs[i].getAttribute('data-tab') === name;
            tabs[i].classList.toggle('active', active);
            tabs[i].setAttribute('aria-selected', active ? 'true' : 'false');
        }
        var panels = document.querySelectorAll('.panel');
        for (var j = 0; j < panels.length; j++) {
            panels[j].classList.toggle('active', panels[j].id === 'tab-' + name);
        }
    }

    function celebrate() {
        var wrap = $('confetti');
        var colors = ['#ffd27a', '#ff8fa3', '#9be7c4', '#9cc8ff', '#d7b3ff', '#ffb36b'];
        for (var i = 0; i < 28; i++) {
            var piece = document.createElement('i');
            piece.style.left = (Math.random() * 100) + '%';
            piece.style.background = colors[i % colors.length];
            piece.style.animationDelay = (Math.random() * 0.35) + 's';
            wrap.appendChild(piece);
            (function (node) {
                setTimeout(function () {
                    if (node.parentNode) {
                        node.parentNode.removeChild(node);
                    }
                }, 2900);
            })(piece);
        }
    }

    function sendText() {
        var message = ($('message').value || '').trim();
        if (!message) {
            feedback('先写一句祝福吧', 'error');
            return;
        }
        if (!ensureOpen()) {
            return;
        }
        state.busy = true;
        refreshControls();
        request('/api/text?' + new URLSearchParams({
            sender: senderValue(),
            message: message,
            wrap: state.wrapId
        }), {method: 'POST'})
            .then(function () {
                $('message').value = '';
                feedback('文字礼物已放到圣诞树下 ✓', 'success');
                celebrate();
                refreshStatus();
            })
            .catch(function (error) {
                feedback(error.message || '发送失败，请重试', 'error');
            })
            .then(function () {
                state.busy = false;
                refreshControls();
            });
    }

    function sendBow() {
        if (!ensureOpen()) {
            return;
        }
        state.busy = true;
        refreshControls();
        request('/api/bow?' + new URLSearchParams({
            sender: senderValue(),
            wrap: state.wrapId
        }), {method: 'POST'})
            .then(function (data) {
                feedback('膜拜成功，礼物和祝福 +1', 'success');
                if (data && typeof data.bowCount === 'number') {
                    $('bowCount').textContent = '已被膜拜 ' + data.bowCount + ' 次';
                }
                celebrate();
                refreshStatus();
            })
            .catch(function (error) {
                feedback(error.message || '膜拜失败，请重试', 'error');
            })
            .then(function () {
                state.busy = false;
                refreshControls();
            });
    }

    function sendMedia(type) {
        var selected = state.selected[type];
        if (!selected) {
            feedback('请先选择' + LABELS[type], 'error');
            return;
        }
        if (!ensureOpen() || state.busy || state.recording) {
            return;
        }
        var label = LABELS[type];
        var progress = $(type + 'Progress');
        state.busy = true;
        refreshControls();
        if (progress) {
            progress.style.width = '0%';
        }
        feedback('正在上传' + label + '礼物… 0%', 'info');
        upload(type, selected, function (fraction) {
            var percent = Math.max(0, Math.min(100, Math.round(fraction * 100)));
            if (progress) {
                progress.style.width = percent + '%';
            }
            feedback('正在上传' + label + '礼物… ' + percent + '%', 'info');
        }).then(function () {
            if (progress) {
                progress.style.width = '100%';
            }
            clearSelected(type);
            feedback(label + '礼物已放到圣诞树下 ✓ 等开启时间一起拆开吧', 'success');
            celebrate();
            refreshStatus();
        }).catch(function (error) {
            if (progress) {
                progress.style.width = '0%';
            }
            feedback(error.message || '上传失败，请重试', 'error');
        }).then(function () {
            state.busy = false;
            refreshControls();
            setTimeout(function () {
                if (progress) {
                    progress.style.width = '0%';
                }
            }, 900);
        });
    }

    // ---------------------------------------------------------------------
    // 语音礼物：长按圆形按钮录音，松开后自动播放预览，预览结束直接发送。
    // getUserMedia / MediaRecorder 只在安全上下文（HTTPS 或 localhost）可用。
    // 默认的局域网 HTTP 页面会通过同一个圆形按钮打开手机录音机，录完同样
    // 自动预览并直接发送。页面不提供音频文件上传入口。
    // ---------------------------------------------------------------------

    function pickAudioMime() {
        if (!window.MediaRecorder || typeof MediaRecorder.isTypeSupported !== 'function') {
            return '';
        }
        var candidates = [
            'audio/mp4;codecs=mp4a.40.2',
            'audio/mp4',
            'audio/webm;codecs=opus',
            'audio/webm',
            'audio/ogg;codecs=opus'
        ];
        for (var i = 0; i < candidates.length; i++) {
            if (MediaRecorder.isTypeSupported(candidates[i])) {
                return candidates[i];
            }
        }
        return '';
    }

    function setupRecorderUi() {
        state.canRecord = !!(window.isSecureContext && window.MediaRecorder
            && navigator.mediaDevices && navigator.mediaDevices.getUserMedia);
        updateRecordUi();
    }

    function clearVoicePreviewTimer() {
        if (state.audioPreviewTimer) {
            clearTimeout(state.audioPreviewTimer);
            state.audioPreviewTimer = null;
        }
    }

    function armVoiceFallbackTimer() {
        clearVoicePreviewTimer();
        var entry = state.selected.audio;
        if (!entry) {
            return;
        }
        var wait = Math.max(3000, Math.min(65000, (entry.durationMs || 0) + 3000));
        state.audioPreviewTimer = setTimeout(function () {
            sendPendingVoice();
        }, wait);
    }

    function updateRecordUi() {
        var button = $('recordBtn');
        var timer = $('recordTimer');
        var hint = $('recordHint');
        if (!button || !timer || !hint) {
            return;
        }
        button.classList.toggle('recording', state.recording);
        button.classList.toggle('pressing', state.holdActive && !state.recording);
        if (state.canRecord) {
            button.setAttribute('aria-label', state.recording ? '松开结束录音' : '按住录音');
        } else {
            button.setAttribute('aria-label', '打开手机录音机录音');
        }
        if (state.recording) {
            timer.textContent = formatDuration(Date.now() - state.recordStart);
            hint.textContent = '正在录音，松开结束（最长 60 秒）';
        } else if (state.audioPreviewing) {
            var current = state.selected.audio;
            timer.textContent = current && current.durationMs > 0
                ? formatDuration(current.durationMs) : '00:00';
            hint.textContent = '正在播放预览，播放结束会自动发送';
        } else if (state.audioSending) {
            hint.textContent = '正在发送语音礼物…';
        } else if (state.recordStarting) {
            hint.textContent = '正在准备麦克风，请保持按住…';
        } else {
            var selected = state.selected.audio;
            timer.textContent = selected && selected.durationMs > 0
                ? formatDuration(selected.durationMs) : '00:00';
            hint.textContent = state.canRecord
                ? '按住圆形按钮录音，松开预览并直接发送；最长 60 秒。首次使用会请求麦克风权限。'
                : '当前是局域网 HTTP 页面，按住或点击圆形按钮会打开手机录音机；录完自动预览并直接发送。';
        }
    }

    function tickRecording() {
        if (!state.recording) {
            return;
        }
        var elapsed = Date.now() - state.recordStart;
        $('recordTimer').textContent = formatDuration(elapsed);
        if (elapsed >= 60000) {
            stopRecording();
        }
    }

    function recordErrorMessage(error) {
        if (error && error.name === 'NotAllowedError') {
            return '没有拿到麦克风权限，请允许后再次按住圆形按钮录音';
        }
        if (error && error.name === 'NotFoundError') {
            return '没有检测到麦克风，请换一部设备或使用手机录音机';
        }
        return '浏览器暂时无法录音，请再试一次';
    }

    function cleanupRecordStream() {
        if (state.recordStream) {
            try {
                state.recordStream.getTracks().forEach(function (track) {
                    track.stop();
                });
            } catch (e) {
            }
            state.recordStream = null;
        }
    }

    function clearRecordTimer() {
        if (state.recordTimer) {
            clearInterval(state.recordTimer);
            state.recordTimer = null;
        }
    }

    function startRecording() {
        if (!state.canRecord || state.recording || state.recordStarting || state.busy) {
            return;
        }
        if (!ensureOpen()) {
            state.holdActive = false;
            updateRecordUi();
            return;
        }
        state.holdActive = true;
        state.recordStarting = true;
        clearSelected('audio');
        updateRecordUi();
        refreshControls();
        navigator.mediaDevices.getUserMedia({audio: true}).then(function (stream) {
            state.recordStarting = false;
            if (!state.holdActive || !isOpenNow() || state.busy) {
                stream.getTracks().forEach(function (track) {
                    track.stop();
                });
                state.recording = false;
                state.holdActive = false;
                updateRecordUi();
                refreshControls();
                if (!isOpenNow()) {
                    feedback('布置礼物的时间已经结束', 'error');
                } else {
                    feedback('麦克风已就绪，请按住圆形按钮录音', 'info');
                }
                return;
            }
            state.recordStream = stream;
            var mime = pickAudioMime();
            var recorder;
            try {
                recorder = mime ? new MediaRecorder(stream, {mimeType: mime}) : new MediaRecorder(stream);
            } catch (e) {
                recorder = new MediaRecorder(stream);
            }
            state.recorder = recorder;
            state.recordChunks = [];
            state.recordDuration = 0;
            recorder.ondataavailable = function (event) {
                if (event.data && event.data.size > 0) {
                    state.recordChunks.push(event.data);
                }
            };
            recorder.onstop = function () {
                finishRecording(recorder);
            };
            recorder.onerror = function () {
                clearRecordTimer();
                cleanupRecordStream();
                state.recordChunks = [];
                state.recorder = null;
                state.recording = false;
                state.recordStarting = false;
                state.holdActive = false;
                state.busy = false;
                updateRecordUi();
                refreshControls();
                feedback('录音失败了，请再按住按钮试一次', 'error');
            };
            recorder.start();
            state.recording = true;
            state.recordStart = Date.now();
            clearRecordTimer();
            state.recordTimer = setInterval(tickRecording, 200);
            updateRecordUi();
            refreshControls();
            feedback('正在录音…松开结束', 'info');
        }).catch(function (error) {
            state.recordStarting = false;
            state.holdActive = false;
            cleanupRecordStream();
            state.recording = false;
            state.recorder = null;
            updateRecordUi();
            refreshControls();
            feedback(recordErrorMessage(error), 'error');
        });
    }

    function stopRecording() {
        if (!state.recording || !state.recorder) {
            return;
        }
        state.recordDuration = Date.now() - state.recordStart;
        state.recording = false;
        state.holdActive = false;
        clearRecordTimer();
        state.busy = true;
        updateRecordUi();
        refreshControls();
        feedback('正在准备语音预览…', 'info');
        try {
            state.recorder.stop();
        } catch (e) {
            cleanupRecordStream();
            state.recorder = null;
            state.busy = false;
            updateRecordUi();
            refreshControls();
            feedback('录音失败了，请再按住按钮试一次', 'error');
        }
    }

    function finishRecording(recorder) {
        var mime = (recorder && recorder.mimeType) || 'audio/webm';
        var blob = new Blob(state.recordChunks, {type: mime});
        state.recordChunks = [];
        state.recorder = null;
        cleanupRecordStream();
        state.busy = false;
        var duration = state.recordDuration;
        if (!blob || blob.size < 200 || duration < 300) {
            updateRecordUi();
            refreshControls();
            feedback('录得太短了，请按住按钮多录一会儿', 'error');
            return;
        }
        var ext = mime.indexOf('mp4') >= 0 ? 'm4a'
            : (mime.indexOf('ogg') >= 0 ? 'ogg' : (mime.indexOf('aac') >= 0 ? 'aac' : 'webm'));
        setSelected('audio', blob, '语音消息.' + ext, mime, duration);
        prepareVoicePreview();
    }

    function prepareVoicePreview() {
        var entry = state.selected.audio;
        if (!entry) {
            return;
        }
        var player = $('audioPreview');
        if (!player) {
            return;
        }
        state.busy = true;
        state.audioPreviewing = true;
        state.audioSending = false;
        state.holdActive = false;
        var retryButton = $('btnAudioRetry');
        if (retryButton) {
            retryButton.hidden = true;
        }
        updateRecordUi();
        refreshControls();
        player.onended = function () {
            sendPendingVoice();
        };
        player.onloadedmetadata = function () {
            if (!state.selected.audio) {
                return;
            }
            var duration = 0;
            try {
                if (isFinite(player.duration) && player.duration > 0) {
                    duration = Math.round(player.duration * 1000);
                }
            } catch (e) {
            }
            if (duration > 0) {
                state.selected.audio.durationMs = duration;
                updateAudioLabel();
                armVoiceFallbackTimer();
            }
        };
        player.onerror = function () {
            if (state.audioSending) {
                return;
            }
            feedback('预览播放失败，正在直接发送语音', 'error');
            setTimeout(function () {
                sendPendingVoice();
            }, 300);
        };
        armVoiceFallbackTimer();
        feedback('正在播放预览，播放结束会自动发送', 'info');
        try {
            var promise = player.play();
            if (promise && typeof promise.catch === 'function') {
                promise.catch(function () {
                    if (state.audioPreviewing && state.selected.audio && !state.audioSending) {
                        feedback('请点一下预览播放，播放结束会自动发送', 'info');
                    }
                });
            }
        } catch (e) {
            setTimeout(function () {
                sendPendingVoice();
            }, 300);
        }
    }

    function sendPendingVoice() {
        if (state.audioSending) {
            return;
        }
        var entry = state.selected.audio;
        if (!entry) {
            return;
        }
        if (!ensureOpen()) {
            state.audioPreviewing = false;
            state.busy = false;
            var retryButton = $('btnAudioRetry');
            if (retryButton) {
                retryButton.hidden = true;
            }
            updateRecordUi();
            refreshControls();
            return;
        }
        clearVoicePreviewTimer();
        var player = $('audioPreview');
        if (player) {
            player.onended = null;
            player.onloadedmetadata = null;
            player.onerror = null;
        }
        state.audioPreviewing = false;
        state.audioSending = true;
        state.busy = true;
        var retry = $('btnAudioRetry');
        if (retry) {
            retry.hidden = true;
        }
        updateRecordUi();
        refreshControls();
        feedback('正在发送语音礼物…', 'info');
        upload('audio', entry).then(function () {
            state.audioSending = false;
            state.busy = false;
            clearSelected('audio');
            feedback('语音礼物已放到圣诞树下 ✓ 播放完就直接发送啦', 'success');
            celebrate();
            refreshStatus();
        }).catch(function (error) {
            state.audioSending = false;
            state.busy = false;
            var retryButton2 = $('btnAudioRetry');
            if (retryButton2) {
                retryButton2.hidden = false;
            }
            feedback(error.message || '发送失败，请重试', 'error');
        }).then(function () {
            updateRecordUi();
            refreshControls();
        });
    }

    function handleAudioCapture(input) {
        var file = input.files && input.files[0];
        input.value = '';
        if (!file) {
            return;
        }
        var validation = validateFile('audio', file);
        if (validation) {
            feedback(validation, 'error');
            return;
        }
        if (state.recording || state.recordStarting || state.busy || state.audioSending) {
            return;
        }
        if (!ensureOpen()) {
            return;
        }
        setSelected('audio', file, file.name || '语音消息', file.type, 0);
        prepareVoicePreview();
    }

    function abortRecording() {
        state.recording = false;
        state.recordStarting = false;
        state.holdActive = false;
        clearRecordTimer();
        cleanupRecordStream();
        var recorder = state.recorder;
        state.recorder = null;
        state.recordChunks = [];
        if (recorder) {
            recorder.onstop = null;
            recorder.ondataavailable = null;
            recorder.onerror = null;
            try {
                recorder.stop();
            } catch (e) {
            }
        }
        updateRecordUi();
        refreshControls();
    }

    function onRecordPointerDown(event) {
        if (event.button !== undefined && event.button !== 0) {
            return;
        }
        var button = $('recordBtn');
        if (!state.canRecord) {
            button.classList.add('pressing');
            return;
        }
        event.preventDefault();
        if (event.pointerId !== undefined) {
            try {
                button.setPointerCapture(event.pointerId);
            } catch (e) {
            }
        }
        button.classList.add('pressing');
        startRecording();
    }

    function onRecordPointerUp() {
        var button = $('recordBtn');
        if (button) {
            button.classList.remove('pressing');
        }
        if (!state.canRecord) {
            return;
        }
        state.holdActive = false;
        if (state.recording) {
            stopRecording();
        }
        updateRecordUi();
    }

    function init() {
        var tabs = document.querySelectorAll('.tab');
        for (var i = 0; i < tabs.length; i++) {
            (function (tab) {
                tab.addEventListener('click', function () {
                    switchTab(tab.getAttribute('data-tab'));
                });
            })(tabs[i]);
        }
        $('sendText').addEventListener('click', sendText);
        $('bowBtn').addEventListener('click', sendBow);
        $('sendImage').addEventListener('click', function () {
            sendMedia('image');
        });
        $('sendVideo').addEventListener('click', function () {
            sendMedia('video');
        });
        $('btnImagePick').addEventListener('click', function () {
            $('imageFile').click();
        });
        $('btnVideoCapture').addEventListener('click', function () {
            $('videoCapture').click();
        });
        $('btnVideoPick').addEventListener('click', function () {
            $('videoFile').click();
        });
        $('imageFile').addEventListener('change', function () {
            handleFileInput(this, 'image');
        });
        $('videoCapture').addEventListener('change', function () {
            handleFileInput(this, 'video');
        });
        $('videoFile').addEventListener('change', function () {
            handleFileInput(this, 'video');
        });
        $('audioCapture').addEventListener('change', function () {
            handleAudioCapture(this);
        });
        $('recordBtn').addEventListener('pointerdown', onRecordPointerDown);
        window.addEventListener('pointerup', onRecordPointerUp);
        window.addEventListener('pointercancel', onRecordPointerUp);
        $('recordBtn').addEventListener('contextmenu', function (event) {
            event.preventDefault();
        });
        $('recordBtn').addEventListener('click', function () {
            if (state.canRecord) {
                return;
            }
            if (state.busy || state.recording || state.recordStarting) {
                return;
            }
            $('audioCapture').click();
        });
        $('btnAudioRetry').addEventListener('click', function () {
            sendPendingVoice();
        });

        var sender = $('sender');
        try {
            sender.value = localStorage.getItem('giftstation_sender') || '';
        } catch (e) {
        }
        sender.addEventListener('input', function () {
            try {
                localStorage.setItem('giftstation_sender', sender.value.trim());
            } catch (e) {
            }
        });

        setupRecorderUi();
        renderWraps();
        refreshControls();
        setInterval(function () {
            if (state.status) {
                renderStatus();
                refreshControls();
            }
        }, 1000);
        setInterval(refreshStatus, 3000);
        document.addEventListener('visibilitychange', function () {
            if (!document.hidden) {
                refreshStatus();
            } else if (state.recording || state.recordStarting) {
                abortRecording();
            }
        });
        window.addEventListener('pagehide', function () {
            clearRecordTimer();
            clearVoicePreviewTimer();
            cleanupRecordStream();
        });
        refreshStatus();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
