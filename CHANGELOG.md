# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.6.0] - 2027-01-01

### Changed

- The client is built on Tank Royale 1.8.0 and runs engine behavior version 4. Results recorded with an older behavior version are kept apart and not sent.
- A bot has at least 300 milliseconds for the first turn of each round, so a bot that starts slowly no longer loses that turn.

## [0.5.1] - 2026-12-05

### Fixed

- The client image uses Tank Royale 1.5.0 so the Rumble's TwinDuel startup reference battle can run. Ranked results still use engine behavior version 2.

## [0.5.0] - 2026-11-29

### Changed

- The client is built on Tank Royale 1.4.0 and runs engine behavior version 2, the version the current desktop program runs. Results recorded with behavior version 1 are kept apart and not sent.
- Before its first battle the client compares its engine behavior version with the one the Rumble pins. When they differ it stops with one plain message, telling you to pull the newest image when the Rumble is ahead, instead of failing every battle.
- The monthly runtime refresh takes only a supported .NET LTS, and a Python version only once it has been built for every image platform.
- The image keeps its program files owned by root, so a bot cannot change them, and `latest` moves only for the highest release on main.

## [0.4.0] - 2026-11-15

### Changed

- The image downloads Java (Eclipse Temurin from Adoptium), .NET (the SDK from Microsoft) and Python (CPython as Astral's python-build-standalone build) from their official sources and checks each against its published checksum, as it already did for Node.js, instead of installing them from Ubuntu's packages. The image can now hold a new runtime version as soon as the runtime list names it.
- The monthly runtime refresh moves Python to a new minor version only once its first patch release (x.y.1) is out.
- Ranked battles only include bots that declare the battle's game type in the catalog's `gameTypes`, so a bot built for 1v1 alone is no longer put into melee battles, whose results the Rumble would reject. A catalog entry without `gameTypes` still plays every game type of its kind.

## [0.3.0] - 2026-10-20

### Changed

- `submit` no longer posts result issues through the GitHub API and no longer needs a token. It writes each batch of results to a plain text file under `.rumble-client/submissions` (split by size as well as by the limit of sixty results) and prints the result form address; you paste the file into the form, press Create, and run `submit` again later to collect the receipt. Outside contributors could not create a repository-scoped token and the API dropped the submission label, so their issues were never processed.

### Fixed

- Configuration validation no longer prints a stale message claiming battle execution is unavailable.

## [0.2.0] - 2026-09-15

### Fixed

- Team battles (twinduel) failed to boot with "Team member directory not found": bot cache preparation now publishes the sibling-named alias directory Tank Royale's booter expects for each team member.
- Bumped the pinned Tank Royale commit, which also fixes team member scripts failing to launch from a directory name containing a space.

## [0.1.0] - 2026-09-13

### Changed

- Updated the pinned Tank Royale Battle Runner and container source to 1.3.1.
- The `docker/rumble.sh` and `docker/rumble.ps1` launchers now default to the published `ghcr.io/robocode-dev/rumble-client:latest` image instead of the local-only `rumble-client:dev`, so you can pull and run without building or tagging an image. To use a locally built image, pass its name as the launcher's image argument.

### Added

- Published container image: tagging a release now builds and pushes `ghcr.io/robocode-dev/rumble-client` so contributors can `docker pull` it instead of building it themselves. See `RELEASING.md` for the release steps.
