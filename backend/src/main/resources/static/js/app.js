// backend/src/main/resources/static/js/app.js
(function () {
    'use strict';

    /**
     * Returns CSRF header name and token from <meta> tags rendered by layout/main.html.
     */
    window.samCsrf = function () {
        const tokenMeta = document.querySelector('meta[name="_csrf"]');
        const headerMeta = document.querySelector('meta[name="_csrf_header"]');
        return {
            token: tokenMeta ? tokenMeta.getAttribute('content') : '',
            header: headerMeta ? headerMeta.getAttribute('content') : 'X-CSRF-TOKEN'
        };
    };

    /**
     * Wrapper around fetch() that automatically attaches CSRF header for unsafe HTTP methods.
     */
    window.samFetch = function (url, options) {
        const opts = Object.assign({}, options || {});
        const method = (opts.method || 'GET').toUpperCase();
        const headers = new Headers(opts.headers || {});
        headers.set('X-Requested-With', 'XMLHttpRequest');

        if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
            const csrf = window.samCsrf();
            if (csrf.token) {
                headers.set(csrf.header, csrf.token);
            }
        }
        opts.headers = headers;
        return fetch(url, opts);
    };

    /**
     * Detects semantic variant (danger | warning | success | primary) from explicit data attribute or submit button classes.
     */
    function detectConfirmVariant(el) {
        const explicit = (el.getAttribute('data-confirm-variant') || '').trim().toLowerCase();
        if (['danger', 'warning', 'success', 'primary'].includes(explicit)) {
            return explicit;
        }
        const btn = el.tagName === 'FORM' ? el.querySelector('button[type="submit"], input[type="submit"]') : el;
        const cls = btn ? btn.className : '';
        if (cls.includes('danger')) return 'danger';
        if (cls.includes('warning')) return 'warning';
        if (cls.includes('success')) return 'success';
        return 'primary';
    }

    /**
     * Global professional Bootstrap 5 Confirmation Modal replacing native window.confirm().
     */
    function initConfirmModal() {
        const modalEl = document.getElementById('samConfirmModal');
        if (!modalEl || !window.bootstrap || !bootstrap.Modal) {
            return;
        }

        const bsModal = bootstrap.Modal.getOrCreateInstance(modalEl);
        const iconWrap = document.getElementById('samConfirmIconWrap');
        const iconEl = document.getElementById('samConfirmIcon');
        const titleEl = document.getElementById('samConfirmTitle');
        const messageEl = document.getElementById('samConfirmMessage');
        const okBtn = document.getElementById('samConfirmOkBtn');

        const variantConfig = {
            danger: {
                icon: 'bi-exclamation-triangle-fill',
                btnClass: 'btn-danger',
                defaultTitle: 'Xác nhận thao tác quan trọng',
                defaultOk: 'Xác nhận thực hiện'
            },
            warning: {
                icon: 'bi-exclamation-circle-fill',
                btnClass: 'btn-warning',
                defaultTitle: 'Xác nhận tiếp tục',
                defaultOk: 'Tiếp tục'
            },
            success: {
                icon: 'bi-check-circle-fill',
                btnClass: 'btn-success',
                defaultTitle: 'Xác nhận phê duyệt',
                defaultOk: 'Đồng ý'
            },
            primary: {
                icon: 'bi-question-circle-fill',
                btnClass: 'btn-primary',
                defaultTitle: 'Xác nhận thao tác',
                defaultOk: 'Xác nhận'
            }
        };

        let pendingCallback = null;

        window.samConfirm = function (options) {
            const variant = variantConfig[options.variant] ? options.variant : 'primary';
            const cfg = variantConfig[variant];

            iconWrap.className = 'sam-confirm-icon variant-' + variant;
            iconEl.className = 'bi ' + cfg.icon;
            titleEl.textContent = options.title || cfg.defaultTitle;
            messageEl.textContent = options.message || 'Bạn có chắc chắn muốn thực hiện thao tác này?';

            okBtn.className = 'btn px-4 ' + cfg.btnClass;
            okBtn.disabled = false;
            okBtn.textContent = options.okText || cfg.defaultOk;

            pendingCallback = typeof options.onConfirm === 'function' ? options.onConfirm : null;
            bsModal.show();
        };

        okBtn.addEventListener('click', function () {
            if (!pendingCallback) {
                bsModal.hide();
                return;
            }
            const cb = pendingCallback;
            pendingCallback = null;
            okBtn.disabled = true;
            okBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-1" role="status" aria-hidden="true"></span>Đang xử lý...';
            bsModal.hide();
            cb();
        });

        modalEl.addEventListener('hidden.bs.modal', function () {
            pendingCallback = null;
            okBtn.disabled = false;
        });

        // Delegate form submissions that declare data-confirm
        document.addEventListener('submit', function (e) {
            const form = e.target;
            if (!form || !form.matches || !form.matches('form[data-confirm]')) {
                return;
            }
            if (form.dataset.samConfirmed === 'true') {
                form.dataset.samConfirmed = '';
                return;
            }
            // Let browser native validation run first if form does not have novalidate
            if (!form.hasAttribute('novalidate') && typeof form.checkValidity === 'function' && !form.checkValidity()) {
                return;
            }

            e.preventDefault();
            e.stopPropagation();

            const variant = detectConfirmVariant(form);
            const submitBtn = form.querySelector('button[type="submit"]');
            const okText = form.getAttribute('data-confirm-ok')
                || (submitBtn && submitBtn.textContent.trim() ? submitBtn.textContent.trim() : null);

            window.samConfirm({
                title: form.getAttribute('data-confirm-title'),
                message: form.getAttribute('data-confirm'),
                okText: okText,
                variant: variant,
                onConfirm: function () {
                    form.dataset.samConfirmed = 'true';
                    if (typeof form.requestSubmit === 'function') {
                        form.requestSubmit();
                    } else {
                        form.submit();
                    }
                }
            });
        });

        // Delegate clicks on links/buttons that declare data-confirm (outside forms)
        document.addEventListener('click', function (e) {
            const trigger = e.target.closest('a[data-confirm], button[data-confirm]');
            if (!trigger) return;

            if (trigger.dataset.samConfirmed === 'true') {
                trigger.dataset.samConfirmed = '';
                return;
            }

            e.preventDefault();
            e.stopPropagation();

            const variant = detectConfirmVariant(trigger);
            window.samConfirm({
                title: trigger.getAttribute('data-confirm-title'),
                message: trigger.getAttribute('data-confirm'),
                okText: trigger.getAttribute('data-confirm-ok') || trigger.textContent.trim(),
                variant: variant,
                onConfirm: function () {
                    if (trigger.tagName === 'A' && trigger.href) {
                        window.location.href = trigger.href;
                    } else {
                        trigger.dataset.samConfirmed = 'true';
                        trigger.click();
                    }
                }
            });
        });
    }

    /**
     * Enhances .sam-dropzone wrappers with selected filename badge, image preview, and drag-and-drop.
     */
    function initDropzones() {
        document.querySelectorAll('.sam-dropzone').forEach(function (zone) {
            const input = zone.querySelector('input[type="file"]');
            if (!input) return;

            const badge = zone.querySelector('.sam-dropzone-filebadge');
            const badgeText = zone.querySelector('.sam-dropzone-filename');
            const previewImg = zone.querySelector('.sam-dropzone-preview');
            let currentObjectUrl = null;

            function formatBytes(bytes) {
                if (!bytes || bytes <= 0) return '';
                if (bytes < 1024) return bytes + ' B';
                if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
                return (bytes / (1024 * 1024)).toFixed(2) + ' MB';
            }

            function renderSelection() {
                const file = input.files && input.files.length > 0 ? input.files[0] : null;
                if (currentObjectUrl) {
                    URL.revokeObjectURL(currentObjectUrl);
                    currentObjectUrl = null;
                }

                if (!file) {
                    zone.classList.remove('has-file');
                    if (badgeText) badgeText.textContent = '';
                    if (previewImg) {
                        previewImg.classList.remove('is-visible');
                        previewImg.removeAttribute('src');
                    }
                    return;
                }

                zone.classList.add('has-file');
                const sizeText = formatBytes(file.size);
                const label = sizeText ? file.name + ' (' + sizeText + ')' : file.name;
                if (badgeText) {
                    badgeText.textContent = label;
                } else if (badge) {
                    badge.textContent = label;
                }

                if (previewImg && file.type && file.type.startsWith('image/')) {
                    currentObjectUrl = URL.createObjectURL(file);
                    previewImg.src = currentObjectUrl;
                    previewImg.classList.add('is-visible');
                } else if (previewImg) {
                    previewImg.classList.remove('is-visible');
                    previewImg.removeAttribute('src');
                }
            }

            input.addEventListener('change', renderSelection);

            ['dragenter', 'dragover'].forEach(function (evtName) {
                zone.addEventListener(evtName, function (e) {
                    e.preventDefault();
                    zone.classList.add('is-dragover');
                });
            });

            ['dragleave', 'dragend'].forEach(function (evtName) {
                zone.addEventListener(evtName, function () {
                    zone.classList.remove('is-dragover');
                });
            });

            zone.addEventListener('drop', function (e) {
                e.preventDefault();
                zone.classList.remove('is-dragover');
                if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length > 0) {
                    try {
                        input.files = e.dataTransfer.files;
                        input.dispatchEvent(new Event('change', { bubbles: true }));
                    } catch (err) {
                        renderSelection();
                    }
                }
            });
        });
    }

    /**
     * Enables show/hide password eye toggles declared with [data-toggle-password="#inputId"].
     */
    function initPasswordToggles() {
        document.querySelectorAll('[data-toggle-password]').forEach(function (btn) {
            btn.addEventListener('click', function () {
                const selector = btn.getAttribute('data-toggle-password');
                const input = selector ? document.querySelector(selector) : null;
                if (!input) return;

                const isHidden = input.type === 'password';
                input.type = isHidden ? 'text' : 'password';
                const icon = btn.querySelector('i');
                if (icon) {
                    icon.className = isHidden ? 'bi bi-eye-slash' : 'bi bi-eye';
                }
                btn.setAttribute('aria-label', isHidden ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
            });
        });
    }

    document.addEventListener('DOMContentLoaded', function () {
        initConfirmModal();
        initDropzones();
        initPasswordToggles();

        // Auto-dismiss flash alerts with .alert-auto-dismiss after 5 seconds
        document.querySelectorAll('.alert-auto-dismiss').forEach(function (alertEl) {
            setTimeout(function () {
                if (window.bootstrap && bootstrap.Alert) {
                    bootstrap.Alert.getOrCreateInstance(alertEl).close();
                } else {
                    alertEl.remove();
                }
            }, 5000);
        });

        // Mark single notification read when clicked from navbar dropdown
        document.querySelectorAll('.sam-notif-item[data-notif-id]').forEach(function (link) {
            link.addEventListener('click', function () {
                const id = link.getAttribute('data-notif-id');
                if (id && link.classList.contains('unread')) {
                    window.samFetch('/notifications/' + id + '/read', { method: 'POST' })
                        .catch(function () { /* ignore background error */ });
                }
            });
        });
    });
})();
