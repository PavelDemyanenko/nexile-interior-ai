# DesignGen Makefile

.PHONY: help up down logs api worker build test clean

help:
	@echo "DesignGen Commands:"
	@echo ""
	@echo "  make up          - Start all Docker services"
	@echo "  make down        - Stop all Docker services"
	@echo "  make logs        - Show all logs"
	@echo "  make api         - Show API logs"
	@echo "  make worker      - Show Worker logs"
	@echo "  make build       - Build the application"
	@echo "  make test        - Run tests"
	@echo "  make clean       - Clean and rebuild"

up:
	docker compose up -d
	@echo "✅ All services started"
	@echo "📍 API: http://localhost:8080"
	@echo "📍 Health: http://localhost:8080/actuator/health"

down:
	docker compose down

logs:
	docker compose logs -f

api:
	docker compose logs -f designgen-api

worker:
	docker compose logs -f designgen-worker

build:
	mvn clean compile -DskipTests

test:
	mvn test

clean:
	docker compose down -v
	mvn clean
