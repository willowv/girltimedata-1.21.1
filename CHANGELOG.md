# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## Unreleased

### Added
- Custom tooltips for the following items:
  - Friends for Life Collar and Pet Roster
  - Estrogen estrogen chip cookie
  - Supplementaries pancake and rope (renamed to "Flax Rope")
  - Quark soul bead, glow shroom, iron grate
  - Farmers Delight rope (renamed to "Straw Rope")
  - Modded vanilla items: Goat horn, Ender eye, scaffolding, hoes, and shulker shells

### Changed
- Reduced Cartographer-induced lag
  - Cartographer map trades no longer skip existing chunks, so they may be maps to destinations you've already found maps for (as opposed to multiple novice cartographers needing to find new instances of overlapping buildings)
  - Cartographer only offers 2 maps per level instead of 3
  - Reduced search radius for cartographer maps; cartographers will only look up to 7000-9890 blocks away (because the circles are square)

### Fixed
- Removed a Cartographer trade entry for a structure that didn't exist
- Patched an NBT issue in IDAS Haunted Manor that prevented it from generating correctly