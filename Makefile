# SceneSense developer commands. Run `make help`.
COMPOSE := docker compose -f infra/docker-compose.yml

.PHONY: help up down dev api web test test-api test-web test-e2e lint format jwt-keys

help:
	@grep -E '^[a-z-]+:.*?## ' $(MAKEFILE_LIST) | awk -F':.*?## ' '{printf "  %-10s %s\n", $$1, $$2}'

up: ## Start MongoDB (Atlas local) in Docker
	$(COMPOSE) up -d mongo

down: ## Stop the Docker stack
	$(COMPOSE) down

dev: ## Run the API and the web app with live reload (needs `make up`)
	$(MAKE) -j2 api web

api: ## Run the API on :8080
	cd backend && ./mvnw -q spring-boot:run

web: ## Run the web app on :3000 (proxies /api to :8080)
	cd frontend && API_PROXY_TARGET=$${API_PROXY_TARGET:-http://localhost:8080} npm run dev

test: test-api test-web ## Run every test suite

test-api: ## Backend unit + integration tests (Docker, or SCENESENSE_TEST_MONGODB_URI)
	cd backend && ./mvnw -B verify

test-web: ## Frontend tests
	cd frontend && npm test

test-e2e: ## Browser tests (Playwright; builds the web app first)
	cd frontend && npm run build && npm run e2e

lint: ## Formatting, lint and type checks
	cd backend && ./mvnw -B -q spotless:check
	cd frontend && npm run lint && npm run typecheck && npm run format:check

format: ## Apply formatters
	cd backend && ./mvnw -B -q spotless:apply
	cd frontend && npm run format

jwt-keys: ## Generate an ES256 key pair into ./secrets (git-ignored)
	./scripts/generate-jwt-keys.sh
