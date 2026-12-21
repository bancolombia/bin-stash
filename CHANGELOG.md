# Changelog

## [Unreleased](https://github.com/bancolombia/bin-stash/tree/HEAD)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.3.0...HEAD)

**Implemented enhancements:**

- feat\(bin-stash-valkey\): centralized and hybrid cache support via Valkey Glide [\#104](https://github.com/bancolombia/bin-stash/issues/104)

## [v2.3.0](https://github.com/bancolombia/bin-stash/tree/v2.3.0) (2026-12-21)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.2.1...v2.3.0)

**Fixed bugs:**

- fix: MemoryStash.keys treats glob patterns as raw regex [\#81](https://github.com/bancolombia/bin-stash/issues/81)
- fix: hybrid sync runs after local failures, drops centralized errors and doesn't propagate map evictions [\#78](https://github.com/bancolombia/bin-stash/issues/78)
- fix: hybrid setGetAll stores every member under the same key and then returns 1 element [\#77](https://github.com/bancolombia/bin-stash/issues/77)
- fix: hybrid set sync, failed-write sync and dropped sync errors [\#95](https://github.com/bancolombia/bin-stash/pull/95) ([luisgomez29](https://github.com/luisgomez29))

**Merged pull requests:**

- build\(deps\): update dependencies [\#110](https://github.com/bancolombia/bin-stash/pull/110) ([app-toolkit-opensource-innersource[bot]](https://github.com/apps/app-toolkit-opensource-innersource))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.39.4 to 4.39.5 [\#109](https://github.com/bancolombia/bin-stash/pull/109) ([dependabot[bot]](https://github.com/apps/dependabot))
- feat: Valkey \(Glide\) support for centralized and hybrid cache \(\#104\) [\#108](https://github.com/bancolombia/bin-stash/pull/108) ([cardres2206](https://github.com/cardres2206))
- ci: use the dependabot commit prefix in the updater workflow [\#107](https://github.com/bancolombia/bin-stash/pull/107) ([luisgomez29](https://github.com/luisgomez29))
- docs: add a status column to the compatibility table [\#106](https://github.com/bancolombia/bin-stash/pull/106) ([luisgomez29](https://github.com/luisgomez29))
- build\(deps-dev\): bump cross-spawn from 7.0.6 to 7.1.2 [\#105](https://github.com/bancolombia/bin-stash/pull/105) ([dependabot[bot]](https://github.com/apps/dependabot))
- ci: release only when release.yml is run by hand [\#101](https://github.com/bancolombia/bin-stash/pull/101) ([luisgomez29](https://github.com/luisgomez29))
- fix: treat MemoryStash.keys patterns as Redis globs, not raw regex [\#100](https://github.com/bancolombia/bin-stash/pull/100) ([ZYZ666-RGB](https://github.com/ZYZ666-RGB))

## [v2.2.1](https://github.com/bancolombia/bin-stash/tree/v2.2.1) (2026-11-30)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.2.0...v2.2.1)

**Fixed bugs:**

- fix: unreadable cached value raises NullPointerException and logs the cached value [\#79](https://github.com/bancolombia/bin-stash/issues/79)
- chore: treat unreadable cached values as a cache miss [\#90](https://github.com/bancolombia/bin-stash/pull/90) ([luisgomez29](https://github.com/luisgomez29))

**Security fixes:**

- ci: harden workflows \(Codecov bash uploader, unpinned actions\) and enable private vulnerability reporting [\#87](https://github.com/bancolombia/bin-stash/issues/87)
- ci: harden workflows against supply-chain attacks [\#91](https://github.com/bancolombia/bin-stash/pull/91) ([luisgomez29](https://github.com/luisgomez29))

**Closed issues:**

- perf: RedisStash.setGetAll makes one GET per set member \(N+1\) [\#85](https://github.com/bancolombia/bin-stash/issues/85)

**Merged pull requests:**

- chore\(deps\): update dependencies [\#99](https://github.com/bancolombia/bin-stash/pull/99) ([app-toolkit-opensource-innersource[bot]](https://github.com/apps/app-toolkit-opensource-innersource))
- perf: batch RedisStash.setGetAll reads with MGET [\#98](https://github.com/bancolombia/bin-stash/pull/98) ([ZYZ666-RGB](https://github.com/ZYZ666-RGB))
- docs: add the code of conduct and update the maintainers contact email [\#97](https://github.com/bancolombia/bin-stash/pull/97) ([luisgomez29](https://github.com/luisgomez29))
- build\(deps\): bump ossf/scorecard-action from 2.5.0 to 2.6.0 [\#96](https://github.com/bancolombia/bin-stash/pull/96) ([dependabot[bot]](https://github.com/apps/dependabot))

## [v2.2.0](https://github.com/bancolombia/bin-stash/tree/v2.2.0) (2026-11-21)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.1.5...v2.2.0)

**Merged pull requests:**

- ci: Update scorecard-action version to v2.5.0 [\#76](https://github.com/bancolombia/bin-stash/pull/76) ([luisgomez29](https://github.com/luisgomez29))
- feat\(deps\): upgrade to Spring Boot 4.2.0 and Lettuce 7.9 [\#67](https://github.com/bancolombia/bin-stash/pull/67) ([app-toolkit-opensource-innersource[bot]](https://github.com/apps/app-toolkit-opensource-innersource))

## [v2.1.5](https://github.com/bancolombia/bin-stash/tree/v2.1.5) (2026-10-23)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.1.4...v2.1.5)

**Merged pull requests:**

- fix\(deps\): update dependencies [\#75](https://github.com/bancolombia/bin-stash/pull/75) ([luisgomez29](https://github.com/luisgomez29))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.38.0 to 4.38.1 [\#69](https://github.com/bancolombia/bin-stash/pull/69) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.37.9 to 4.38.0 [\#68](https://github.com/bancolombia/bin-stash/pull/68) ([dependabot[bot]](https://github.com/apps/dependabot))

## [v2.1.4](https://github.com/bancolombia/bin-stash/tree/v2.1.4) (2026-09-07)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.1.3...v2.1.4)

**Fixed bugs:**

- \[Bug\] RedisProperties overwrites RBAC username and fails to parse replica ports, causing WRONGPASS and UnknownHostException [\#65](https://github.com/bancolombia/bin-stash/issues/65)

**Merged pull requests:**

- build\(deps\): bump github/codeql-action/upload-sarif from 4.37.8 to 4.37.9 [\#66](https://github.com/bancolombia/bin-stash/pull/66) ([dependabot[bot]](https://github.com/apps/dependabot))
- fix\(deps\): update dependencies fix redis properties issues [\#64](https://github.com/bancolombia/bin-stash/pull/64) ([app-toolkit-opensource-innersource[bot]](https://github.com/apps/app-toolkit-opensource-innersource))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.37.7 to 4.37.8 [\#63](https://github.com/bancolombia/bin-stash/pull/63) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump actions/setup-java from 5 to 6 [\#62](https://github.com/bancolombia/bin-stash/pull/62) ([dependabot[bot]](https://github.com/apps/dependabot))

## [v2.1.3](https://github.com/bancolombia/bin-stash/tree/v2.1.3) (2026-08-21)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.1.2...v2.1.3)

**Merged pull requests:**

- ci\(release\): update github-changelog-generator-action to v2.4 [\#61](https://github.com/bancolombia/bin-stash/pull/61) ([luisgomez29](https://github.com/luisgomez29))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.37.6 to 4.37.7 [\#60](https://github.com/bancolombia/bin-stash/pull/60) ([dependabot[bot]](https://github.com/apps/dependabot))
- fix\(deps\): update dependencies [\#59](https://github.com/bancolombia/bin-stash/pull/59) ([app-toolkit-opensource-innersource[bot]](https://github.com/apps/app-toolkit-opensource-innersource))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.37.3 to 4.37.6 [\#58](https://github.com/bancolombia/bin-stash/pull/58) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.37.1 to 4.37.3 [\#57](https://github.com/bancolombia/bin-stash/pull/57) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump ossf/scorecard-action from 2.4.3 to 2.4.4 [\#56](https://github.com/bancolombia/bin-stash/pull/56) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump actions/setup-node from 6 to 7 [\#55](https://github.com/bancolombia/bin-stash/pull/55) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.37.0 to 4.37.1 [\#54](https://github.com/bancolombia/bin-stash/pull/54) ([dependabot[bot]](https://github.com/apps/dependabot))
- ci: add Gradle wrapper update step to updater workflow [\#53](https://github.com/bancolombia/bin-stash/pull/53) ([luisgomez29](https://github.com/luisgomez29))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.36.3 to 4.37.0 [\#52](https://github.com/bancolombia/bin-stash/pull/52) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): bump github/codeql-action/upload-sarif from 4.36.2 to 4.36.3 [\#51](https://github.com/bancolombia/bin-stash/pull/51) ([dependabot[bot]](https://github.com/apps/dependabot))
- build\(deps\): update dependencies [\#50](https://github.com/bancolombia/bin-stash/pull/50) ([app-toolkit-opensource-innersource[bot]](https://github.com/apps/app-toolkit-opensource-innersource))
- build\(deps\): bump actions/checkout from 6 to 7 [\#49](https://github.com/bancolombia/bin-stash/pull/49) ([dependabot[bot]](https://github.com/apps/dependabot))
- ci: update GitHub Actions to use newer action versions [\#48](https://github.com/bancolombia/bin-stash/pull/48) ([luisgomez29](https://github.com/luisgomez29))
- ci: update GitHub Actions to use latest versions of actions [\#47](https://github.com/bancolombia/bin-stash/pull/47) ([luisgomez29](https://github.com/luisgomez29))

## [v2.1.2](https://github.com/bancolombia/bin-stash/tree/v2.1.2) (2026-06-11)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.4.1-beta.1...v2.1.2)

**Merged pull requests:**

- build: update github actions [\#46](https://github.com/bancolombia/bin-stash/pull/46) ([juancgalvis](https://github.com/juancgalvis))
- fix: update dependencies [\#45](https://github.com/bancolombia/bin-stash/pull/45) ([juancgalvis](https://github.com/juancgalvis))

## [v1.4.1-beta.1](https://github.com/bancolombia/bin-stash/tree/v1.4.1-beta.1) (2026-04-06)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.1.1...v1.4.1-beta.1)

## [v2.1.1](https://github.com/bancolombia/bin-stash/tree/v2.1.1) (2026-03-19)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.4.0...v2.1.1)

**Merged pull requests:**

- ci: update GitHub app token action [\#44](https://github.com/bancolombia/bin-stash/pull/44) ([luisgomez29](https://github.com/luisgomez29))
- chore: update GitHub app token action and clean up documentation [\#43](https://github.com/bancolombia/bin-stash/pull/43) ([luisgomez29](https://github.com/luisgomez29))
- fix\(deps\): update dependencies [\#41](https://github.com/bancolombia/bin-stash/pull/41) ([app-toolkit-opensource-innersource[bot]](https://github.com/apps/app-toolkit-opensource-innersource))

## [v1.4.0](https://github.com/bancolombia/bin-stash/tree/v1.4.0) (2026-01-15)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.1.0...v1.4.0)

**Closed issues:**

- Add support for Redis SADD, SMEMBERS and SREM operations to enable safe key indexing [\#38](https://github.com/bancolombia/bin-stash/issues/38)

## [v2.1.0](https://github.com/bancolombia/bin-stash/tree/v2.1.0) (2026-01-06)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.0.1...v2.1.0)

**Merged pull requests:**

- feat: Add set operations to ObjectCache and StringStash interfaces [\#40](https://github.com/bancolombia/bin-stash/pull/40) ([MichaelCuellar](https://github.com/MichaelCuellar))

## [v2.0.1](https://github.com/bancolombia/bin-stash/tree/v2.0.1) (2025-12-19)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v2.0.0...v2.0.1)

**Merged pull requests:**

- fix: update dependencies [\#39](https://github.com/bancolombia/bin-stash/pull/39) ([juancgalvis](https://github.com/juancgalvis))

## [v2.0.0](https://github.com/bancolombia/bin-stash/tree/v2.0.0) (2025-12-09)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.3.2...v2.0.0)

**Merged pull requests:**

- feat!: update spring boot 4 and jackson 3 dependencies [\#37](https://github.com/bancolombia/bin-stash/pull/37) ([ingjohana](https://github.com/ingjohana))

## [v1.3.2](https://github.com/bancolombia/bin-stash/tree/v1.3.2) (2025-09-10)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.3.2-beta.1...v1.3.2)

**Merged pull requests:**

- fix: improved key scanning method with recursive cursor processing [\#35](https://github.com/bancolombia/bin-stash/pull/35) ([gabheadz](https://github.com/gabheadz))

## [v1.3.2-beta.1](https://github.com/bancolombia/bin-stash/tree/v1.3.2-beta.1) (2025-09-02)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.3.1...v1.3.2-beta.1)

## [v1.3.1](https://github.com/bancolombia/bin-stash/tree/v1.3.1) (2025-07-18)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.3.0...v1.3.1)

**Closed issues:**

- Support for Redis SCAN command [\#32](https://github.com/bancolombia/bin-stash/issues/32)

**Merged pull requests:**

- fix\(release\): Update release properties [\#34](https://github.com/bancolombia/bin-stash/pull/34) ([juancgalvis](https://github.com/juancgalvis))

## [v1.3.0](https://github.com/bancolombia/bin-stash/tree/v1.3.0) (2025-06-12)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.2.6...v1.3.0)

**Merged pull requests:**

- feat: Added a method to get keys from repository using pattern and limit. [\#33](https://github.com/bancolombia/bin-stash/pull/33) ([gabheadz](https://github.com/gabheadz))
- build\(conditions\): Use github app only with main branch [\#31](https://github.com/bancolombia/bin-stash/pull/31) ([juancgalvis](https://github.com/juancgalvis))

## [v1.2.6](https://github.com/bancolombia/bin-stash/tree/v1.2.6) (2024-05-20)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.2.5...v1.2.6)

**Closed issues:**

- implement a semantic versioning and automatic semantic release  [\#27](https://github.com/bancolombia/bin-stash/issues/27)
- Add CHANGELOG.md generation [\#26](https://github.com/bancolombia/bin-stash/issues/26)

**Merged pull requests:**

- fix\(updater\): Add dependency updater [\#30](https://github.com/bancolombia/bin-stash/pull/30) ([juancgalvis](https://github.com/juancgalvis))
- ci\(conditions\): Add commit with github app and skip condition when automatic release [\#29](https://github.com/bancolombia/bin-stash/pull/29) ([juancgalvis](https://github.com/juancgalvis))

## [v1.2.5](https://github.com/bancolombia/bin-stash/tree/v1.2.5) (2024-05-03)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.2.4...v1.2.5)

**Merged pull requests:**

- fix: setup semantic release [\#28](https://github.com/bancolombia/bin-stash/pull/28) ([gabheadz](https://github.com/gabheadz))

## [v1.2.4](https://github.com/bancolombia/bin-stash/tree/v1.2.4) (2024-04-18)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.2.3...v1.2.4)

**Merged pull requests:**

- fix\(deps\): Remove deps scan, update deps [\#25](https://github.com/bancolombia/bin-stash/pull/25) ([juancgalvis](https://github.com/juancgalvis))

## [v1.2.3](https://github.com/bancolombia/bin-stash/tree/v1.2.3) (2024-02-22)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.2.2...v1.2.3)

**Merged pull requests:**

- fix/upgrade dependencies [\#24](https://github.com/bancolombia/bin-stash/pull/24) ([gabheadz](https://github.com/gabheadz))

## [v1.2.2](https://github.com/bancolombia/bin-stash/tree/v1.2.2) (2023-10-11)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.2.1...v1.2.2)

**Fixed bugs:**

- Fix in computeTtl method in MemoryStash [\#20](https://github.com/bancolombia/bin-stash/issues/20)

**Merged pull requests:**

- Fix/code smells [\#23](https://github.com/bancolombia/bin-stash/pull/23) ([gabheadz](https://github.com/gabheadz))

## [v1.2.1](https://github.com/bancolombia/bin-stash/tree/v1.2.1) (2023-10-06)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.2.0...v1.2.1)

**Merged pull requests:**

- Fix/update compute ttl method [\#22](https://github.com/bancolombia/bin-stash/pull/22) ([anferodr](https://github.com/anferodr))

## [v1.2.0](https://github.com/bancolombia/bin-stash/tree/v1.2.0) (2023-06-29)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.1.0...v1.2.0)

**Merged pull requests:**

- Update dependencies [\#19](https://github.com/bancolombia/bin-stash/pull/19) ([juancgalvis](https://github.com/juancgalvis))

## [v1.1.0](https://github.com/bancolombia/bin-stash/tree/v1.1.0) (2023-04-10)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.0.5...v1.1.0)

**Closed issues:**

- Improve dependency vulnerability checks [\#15](https://github.com/bancolombia/bin-stash/issues/15)
- Upgrade spring-framework / spring-boot dependencies to 6.x / 3.x train [\#14](https://github.com/bancolombia/bin-stash/issues/14)

**Merged pull requests:**

- fix gradle.yml [\#18](https://github.com/bancolombia/bin-stash/pull/18) ([gabheadz](https://github.com/gabheadz))
- Feature/redis rbac [\#17](https://github.com/bancolombia/bin-stash/pull/17) ([gabheadz](https://github.com/gabheadz))
- Upgraded spring-framework 6.x/spring-boot 3.x, Added dependency checks. [\#16](https://github.com/bancolombia/bin-stash/pull/16) ([gabheadz](https://github.com/gabheadz))
- Fix vulnerability alerts and activate secret scanner [\#12](https://github.com/bancolombia/bin-stash/pull/12) ([dhfherna](https://github.com/dhfherna))

## [v1.0.5](https://github.com/bancolombia/bin-stash/tree/v1.0.5) (2022-05-19)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.0.3...v1.0.5)

**Implemented enhancements:**

- Feature/upgrade spring boot [\#9](https://github.com/bancolombia/bin-stash/pull/9) ([gabheadz](https://github.com/gabheadz))

**Merged pull requests:**

- Updated Readme [\#11](https://github.com/bancolombia/bin-stash/pull/11) ([gabheadz](https://github.com/gabheadz))
-  Add new plugin for publish [\#10](https://github.com/bancolombia/bin-stash/pull/10) ([Gaviria9601](https://github.com/Gaviria9601))
- Create codecov.yml [\#8](https://github.com/bancolombia/bin-stash/pull/8) ([gabheadz](https://github.com/gabheadz))

## [v1.0.3](https://github.com/bancolombia/bin-stash/tree/v1.0.3) (2022-03-01)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v.1.0.2...v1.0.3)

**Implemented enhancements:**

- Add TTL option in save operations [\#6](https://github.com/bancolombia/bin-stash/issues/6)

**Merged pull requests:**

- Added TTL to save operation [\#7](https://github.com/bancolombia/bin-stash/pull/7) ([gabheadz](https://github.com/gabheadz))

## [v.1.0.2](https://github.com/bancolombia/bin-stash/tree/v.1.0.2) (2021-03-16)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.0.2...v.1.0.2)

## [v1.0.2](https://github.com/bancolombia/bin-stash/tree/v1.0.2) (2021-03-16)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/v1.0.1...v1.0.2)

**Implemented enhancements:**

- Code Smell [\#1](https://github.com/bancolombia/bin-stash/issues/1)

## [v1.0.1](https://github.com/bancolombia/bin-stash/tree/v1.0.1) (2021-03-16)

[Full Changelog](https://github.com/bancolombia/bin-stash/compare/4e63a4d9b6bb072a043ffc4e6925ec2914922369...v1.0.1)

**Implemented enhancements:**

- Rename modules for jars to map concise names [\#3](https://github.com/bancolombia/bin-stash/issues/3)

**Merged pull requests:**

- Fix for \#1 [\#5](https://github.com/bancolombia/bin-stash/pull/5) ([gabheadz](https://github.com/gabheadz))
- impl for enhacement \#3 [\#4](https://github.com/bancolombia/bin-stash/pull/4) ([gabheadz](https://github.com/gabheadz))



