PARTED_MODULES := identity recordings summarization transcription donations
MODULES := app infrastructure shared-kernel 

PARTS := api impl client server

PLAIN_TARGETS := $(addprefix build_,$(MODULES))
PART_TARGETS := $(foreach m,$(PARTED_MODULES),$(addprefix build_$(m)_,$(PARTS)))

GRADLE := ./gradlew

DOCKER_COMPOSE := docker compose -f Docker/docker-compose.yaml
DOCKER_SERVICES := identity recordings summarization transcription donations app gateway
DOCKER_TARGETS := $(addprefix docker-up_,$(DOCKER_SERVICES))

.PHONY: build run cache clean lint lint-fix all docker-up docker-down docker-build $(DOCKER_TARGETS) $(PLAIN_TARGETS) $(PART_TARGETS)

build:
	$(GRADLE) build	

lint:
	ktlint

lint-fix:
	ktlint -F

docker-build:
	$(DOCKER_COMPOSE) build

docker-up:
	$(DOCKER_COMPOSE) up -d

docker-down:
	$(DOCKER_COMPOSE) down

define DOCKER_RULE
docker-up_$(1):
	$$(DOCKER_COMPOSE) up -d --build $(1)
endef

define MODULE_RULE
build_$(1):
	$$(GRADLE) :server:$(1):build
endef

define PART_RULE
build_$(1)_$(2):
	$$(GRADLE) :server:$(1):$(2):build
endef

$(foreach m,$(MODULES) $(PARTED_MODULES),$(eval $(call MODULE_RULE,$(m))))
$(foreach m,$(PARTED_MODULES),$(foreach p,$(PARTS),$(eval $(call PART_RULE,$(m),$(p)))))
$(foreach s,$(DOCKER_SERVICES),$(eval $(call DOCKER_RULE,$(s))))
