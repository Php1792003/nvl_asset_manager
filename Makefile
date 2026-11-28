# Makefile — Native Windows Runner (No Docker Required)
# Dung truc tiep: make up | make down | make build | make rebuild | make check | make logs | make status | make test

PS = powershell -NoProfile -ExecutionPolicy Bypass -File scripts/local.ps1

.PHONY: help up serve down restart build rebuild test status logs logs-follow check stop-docker

help:
	@echo Available commands:
	@echo   make up          - Stop conflicting Docker containers, ensure SQL Server, build if needed, start AI + Backend, run checks
	@echo   make serve       - Run make up and stay attached in foreground until Ctrl+C
	@echo   make build       - Install/update AI Python venv + train model + Maven clean package backend JAR
	@echo   make rebuild     - Full rebuild (libraries + JAR) and restart all local services
	@echo   make down        - Stop local Backend and AI Service
	@echo   make restart     - Restart local Backend and AI Service
	@echo   make status      - Show status of SQL Server, AI Service (8000), and Backend (8080)
	@echo   make check       - Verify all live HTTP endpoints, PDF/Excel/QR exports, and inspect logs for errors
	@echo   make logs        - Show latest logs and error/warning summary from Backend and AI Service
	@echo   make logs-follow - Stream Backend log live
	@echo   make test        - Run Maven JUnit 5 unit tests

up:
	$(PS) up

serve:
	$(PS) serve

down:
	$(PS) down

restart:
	$(PS) restart

build:
	$(PS) build

rebuild:
	$(PS) rebuild

test:
	$(PS) test

status:
	$(PS) status

logs:
	$(PS) logs

logs-follow:
	$(PS) logs-follow

check:
	$(PS) check

stop-docker:
	$(PS) stop-docker
