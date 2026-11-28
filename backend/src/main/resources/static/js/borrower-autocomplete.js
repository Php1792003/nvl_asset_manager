// backend/src/main/resources/static/js/borrower-autocomplete.js
(function () {
    'use strict';

    /**
     * Initializes borrower autocomplete widgets marked with [data-borrower-autocomplete].
     * Expected children:
     *   - input[data-borrower-search]
     *   - input[data-borrower-id]
     *   - div[data-borrower-results]
     *   - div[data-borrower-warning] (optional, shown when chosen borrower has overdue loans)
     */
    function initBorrowerAutocomplete(root) {
        const searchInput = root.querySelector('[data-borrower-search]');
        const hiddenIdInput = root.querySelector('[data-borrower-id]');
        const resultsBox = root.querySelector('[data-borrower-results]');
        const warningBox = root.querySelector('[data-borrower-warning]');
        if (!searchInput || !hiddenIdInput || !resultsBox) {
            return;
        }

        let debounceTimer = null;

        function hideResults() {
            resultsBox.classList.add('d-none');
            resultsBox.innerHTML = '';
        }

        function setOverdueWarning(hasOverdue, fullName) {
            if (!warningBox) return;
            if (hasOverdue) {
                warningBox.textContent = 'Cảnh báo: ' + fullName + ' hiện đang có thiết bị quá hạn chưa trả.';
                warningBox.classList.remove('d-none');
            } else {
                warningBox.classList.add('d-none');
                warningBox.textContent = '';
            }
        }

        function renderOptions(items) {
            resultsBox.innerHTML = '';
            if (!items || items.length === 0) {
                const empty = document.createElement('div');
                empty.className = 'list-group-item text-muted small py-2';
                empty.textContent = 'Không tìm thấy cán bộ / giáo viên phù hợp.';
                resultsBox.appendChild(empty);
                resultsBox.classList.remove('d-none');
                return;
            }

            items.forEach(function (user) {
                const btn = document.createElement('button');
                btn.type = 'button';
                btn.className = 'list-group-item list-group-item-action py-2 text-start';

                const topRow = document.createElement('div');
                topRow.className = 'd-flex justify-content-between align-items-center gap-2';

                const nameEl = document.createElement('span');
                nameEl.className = 'fw-semibold small';
                nameEl.textContent = user.fullName;
                topRow.appendChild(nameEl);

                if (user.hasOverdueLoan) {
                    const badge = document.createElement('span');
                    badge.className = 'badge text-bg-danger';
                    badge.textContent = 'Đang quá hạn';
                    topRow.appendChild(badge);
                }

                const subRow = document.createElement('div');
                subRow.className = 'text-muted';
                subRow.style.fontSize = '0.78rem';
                subRow.textContent = '@' + user.username + (user.departmentName ? ' · ' + user.departmentName : '');

                btn.appendChild(topRow);
                btn.appendChild(subRow);

                btn.addEventListener('click', function () {
                    hiddenIdInput.value = user.id;
                    searchInput.value = user.displayName;
                    setOverdueWarning(user.hasOverdueLoan, user.fullName);
                    hideResults();
                });
                resultsBox.appendChild(btn);
            });

            resultsBox.classList.remove('d-none');
        }

        function fetchUsers(query) {
            fetch('/api/users/search?q=' + encodeURIComponent(query || ''))
                .then(function (res) { return res.ok ? res.json() : []; })
                .then(renderOptions)
                .catch(function () { hideResults(); });
        }

        searchInput.addEventListener('input', function () {
            hiddenIdInput.value = '';
            setOverdueWarning(false, '');
            clearTimeout(debounceTimer);
            debounceTimer = setTimeout(function () {
                fetchUsers(searchInput.value.trim());
            }, 200);
        });

        searchInput.addEventListener('focus', function () {
            fetchUsers(searchInput.value.trim());
        });

        document.addEventListener('click', function (e) {
            if (!root.contains(e.target)) {
                hideResults();
            }
        });
    }

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('[data-borrower-autocomplete]').forEach(initBorrowerAutocomplete);
    });
})();
