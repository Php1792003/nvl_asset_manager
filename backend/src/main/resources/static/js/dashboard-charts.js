// backend/src/main/resources/static/js/dashboard-charts.js
(function () {
    'use strict';

    function showEmpty(canvasId, message) {
        const canvas = document.getElementById(canvasId);
        if (!canvas || !canvas.parentElement) return;
        const p = document.createElement('div');
        p.className = 'text-center text-muted small py-5';
        p.textContent = message || 'Chưa có dữ liệu thống kê.';
        canvas.parentElement.replaceChild(p, canvas);
    }

    function hasAnyPositive(arr) {
        return Array.isArray(arr) && arr.some(v => Number(v) > 0);
    }

    document.addEventListener('DOMContentLoaded', function () {
        if (!document.getElementById('chartByStatus') || typeof Chart === 'undefined') {
            return;
        }

        fetch('/api/dashboard/charts')
            .then(res => res.ok ? res.json() : Promise.reject())
            .then(data => {
                // 1. Assets by status (Doughnut)
                if (data.byStatus && hasAnyPositive(data.byStatus.values)) {
                    new Chart(document.getElementById('chartByStatus'), {
                        type: 'doughnut',
                        data: {
                            labels: data.byStatus.labels,
                            datasets: [{
                                data: data.byStatus.values,
                                backgroundColor: data.byStatus.colors,
                                borderWidth: 2,
                                borderColor: '#ffffff'
                            }]
                        },
                        options: {
                            responsive: true,
                            maintainAspectRatio: false,
                            cutout: '62%',
                            plugins: {
                                legend: { position: 'bottom', labels: { boxWidth: 12, padding: 12 } }
                            }
                        }
                    });
                } else {
                    showEmpty('chartByStatus', 'Chưa có dữ liệu thiết bị.');
                }

                // 2. Health level distribution (Doughnut)
                if (data.byHealthLevel && hasAnyPositive(data.byHealthLevel.values)) {
                    new Chart(document.getElementById('chartByHealth'), {
                        type: 'doughnut',
                        data: {
                            labels: data.byHealthLevel.labels,
                            datasets: [{
                                data: data.byHealthLevel.values,
                                backgroundColor: data.byHealthLevel.colors,
                                borderWidth: 2,
                                borderColor: '#ffffff'
                            }]
                        },
                        options: {
                            responsive: true,
                            maintainAspectRatio: false,
                            cutout: '62%',
                            plugins: {
                                legend: { position: 'bottom', labels: { boxWidth: 12, padding: 12 } }
                            }
                        }
                    });
                } else {
                    showEmpty('chartByHealth', 'Chưa có dữ liệu điểm sức khỏe.');
                }

                // 3. Assets by category (Bar)
                if (data.byCategory && data.byCategory.labels.length > 0) {
                    new Chart(document.getElementById('chartByCategory'), {
                        type: 'bar',
                        data: {
                            labels: data.byCategory.labels,
                            datasets: [{
                                label: 'Số lượng thiết bị',
                                data: data.byCategory.values,
                                backgroundColor: '#3b82f6',
                                borderRadius: 6
                            }]
                        },
                        options: {
                            responsive: true,
                            maintainAspectRatio: false,
                            plugins: { legend: { display: false } },
                            scales: {
                                y: { beginAtZero: true, ticks: { precision: 0 } }
                            }
                        }
                    });
                } else {
                    showEmpty('chartByCategory', 'Chưa có dữ liệu theo loại.');
                }

                // 4. Monthly loan counts (Line)
                if (data.monthlyLoans && data.monthlyLoans.labels.length > 0) {
                    new Chart(document.getElementById('chartMonthlyLoans'), {
                        type: 'line',
                        data: {
                            labels: data.monthlyLoans.labels,
                            datasets: [{
                                label: 'Lượt cấp phát',
                                data: data.monthlyLoans.values,
                                borderColor: '#2563eb',
                                backgroundColor: 'rgba(37, 99, 235, 0.12)',
                                fill: true,
                                tension: 0.3,
                                pointRadius: 4,
                                pointBackgroundColor: '#2563eb'
                            }]
                        },
                        options: {
                            responsive: true,
                            maintainAspectRatio: false,
                            plugins: { legend: { display: false } },
                            scales: {
                                y: { beginAtZero: true, ticks: { precision: 0 } }
                            }
                        }
                    });
                } else {
                    showEmpty('chartMonthlyLoans', 'Chưa có lượt mượn nào.');
                }

                // 5. Top frequently damaged assets (Horizontal bar)
                if (data.topDamagedAssets && data.topDamagedAssets.labels.length > 0) {
                    new Chart(document.getElementById('chartTopDamaged'), {
                        type: 'bar',
                        data: {
                            labels: data.topDamagedAssets.labels,
                            datasets: [{
                                label: 'Số lần báo hỏng',
                                data: data.topDamagedAssets.values,
                                backgroundColor: '#ef4444',
                                borderRadius: 5
                            }]
                        },
                        options: {
                            indexAxis: 'y',
                            responsive: true,
                            maintainAspectRatio: false,
                            plugins: { legend: { display: false } },
                            scales: {
                                x: { beginAtZero: true, ticks: { precision: 0 } }
                            }
                        }
                    });
                } else {
                    showEmpty('chartTopDamaged', 'Chưa ghi nhận thiết bị báo hỏng.');
                }

                // 6. Top late borrowers (Horizontal bar)
                if (data.topLateBorrowers && data.topLateBorrowers.labels.length > 0) {
                    const lateDays = data.topLateBorrowers.totalLateDays || [];
                    new Chart(document.getElementById('chartTopLateBorrowers'), {
                        type: 'bar',
                        data: {
                            labels: data.topLateBorrowers.labels,
                            datasets: [{
                                label: 'Số lần trả trễ',
                                data: data.topLateBorrowers.lateCounts,
                                backgroundColor: '#f59e0b',
                                borderRadius: 5
                            }]
                        },
                        options: {
                            indexAxis: 'y',
                            responsive: true,
                            maintainAspectRatio: false,
                            plugins: {
                                legend: { display: false },
                                tooltip: {
                                    callbacks: {
                                        afterLabel: function (ctx) {
                                            const days = lateDays[ctx.dataIndex] || 0;
                                            return 'Tổng số ngày trễ: ' + days + ' ngày';
                                        }
                                    }
                                }
                            },
                            scales: {
                                x: { beginAtZero: true, ticks: { precision: 0 } }
                            }
                        }
                    });
                } else {
                    showEmpty('chartTopLateBorrowers', 'Chưa ghi nhận lượt trả trễ.');
                }
            })
            .catch(() => {
                ['chartByStatus', 'chartByHealth', 'chartByCategory',
                 'chartMonthlyLoans', 'chartTopDamaged', 'chartTopLateBorrowers']
                    .forEach(id => showEmpty(id, 'Không tải được dữ liệu biểu đồ.'));
            });
    });
})();
