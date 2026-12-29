NPM := npm --prefix web

.DEFAULT_GOAL := help

.PHONY: help install dev check test e2e e2eDocker e2eDown up watch down logs ps

help:
	@echo Lệnh có sẵn:
	@echo   make install   Cài thư viện cho web
	@echo   make dev       Chạy web bằng Vite ở http://localhost:5173, API do mock MSW trả lời
	@echo   make check     Lint, kiểm tra kiểu, unit test, build
	@echo   make test      Chạy unit test
	@echo   make e2e       Chạy test Playwright
	@echo   make e2eDocker Chạy các E2E đã chuyển sang API thật trong Docker
	@echo   make e2eDown   Dừng môi trường E2E riêng
	@echo   make up        Build và chạy web, server, PostgreSQL bằng Docker
	@echo   make watch     Như make up, tự cập nhật khi sửa code trong web/ và server/src
	@echo   make down      Dừng và xóa container Docker
	@echo   make logs      Xem log của các container Docker
	@echo   make ps        Xem trạng thái container Docker

web/node_modules:
	$(NPM) install

install:
	$(NPM) install

dev: | web/node_modules
	$(NPM) run dev

check: | web/node_modules
	$(NPM) run check

test: | web/node_modules
	$(NPM) run test

e2e: | web/node_modules
	$(NPM) run e2e

e2eDocker:
	docker compose -p clubee-e2e -f compose.e2e.yaml up -d --build web
	docker compose -p clubee-e2e -f compose.e2e.yaml run --rm --build e2e

e2eDown:
	docker compose -p clubee-e2e -f compose.e2e.yaml down

up:
	docker compose up -d --build
	@echo "Web: http://localhost:5173 (chạy sau khi server và PostgreSQL healthy)"
	@echo Server: http://localhost:8080

watch:
	docker compose up --build --watch

down:
	docker compose down

logs:
	docker compose logs -f

ps:
	docker compose ps
