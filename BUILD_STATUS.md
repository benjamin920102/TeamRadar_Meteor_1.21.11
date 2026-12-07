# 1.21.11 migration status

- Upstream template commit: `6b0dbefc224c16f23221493124b079b71576b442` (configuration retrieved through GitHub).
- Minecraft 1.21.11, Yarn 1.21.11+build.3, Fabric Loader 0.18.2, Fabric Loom 1.14-SNAPSHOT, Meteor 1.21.11-SNAPSHOT, Gradle distribution 9.2.0, Java 21.
- Xaero Minimap 26.6.0 Fabric 1.21.11: Modrinth project 1bokaNcj, version e0EvhWco. XaeroLib 1.8.5 and Fabric API 0.141.3+1.21.11 added for development dependencies; compatibility with exact runtime combination still requires testing.
- `GameProfile.name()` replaces `getName()`. Xaero waypoint constructor uses WaypointColor/WaypointPurpose based on upstream 1.21.11 integration reference. Remaining Xaero calls retained from original source and not verified against the actual binary.
- Original MQTT/Crypto/Wire implementations preserved. The original Python bootstrap and broker runner are replaced by Maven/Gradle dependency resolution and Java protocolTest task. No Python needed for builds.
- The existing 8.10.2 Wrapper launcher was retained, configured to download Gradle 9.2.0 with its official SHA-256. The exact upstream wrapper binary could not be downloaded to the build environment.
- Build attempt: `./gradlew --no-daemon build` failed before dependency resolution with `java.net.UnknownHostException: services.gradle.org`. See BUILD_ATTEMPT.log. No claim of compile success or in-game verification. No compiled mod JAR supplied. CI is included but not run.
- Mod version bumped to 1.1.0; old JAR removed from distribution to prevent installing the wrong game version.

- Offline Java 21 Crypto-only smoke test passed (roundtrip, random IV, tamper rejection). This does not verify the mod build.

- CI updated to publish prereleases after a successful build on the repository default branch (push or manual dispatch). Pull requests and other branches only build. Workflow structure and embedded shell syntax checked locally; actual GitHub Actions execution and release publication are not verified.

- Runtime metadata now accepts any Xaero Minimap version (`*`); World Map remains an unrestricted suggestion. No TeamRadar-specific XaeroLib version constraint. Development dependencies remain pinned for reproducible builds. Other Xaero versions have not been tested.

- 1.1.1 hotfix: Add nonempty authors metadata using the existing LICENSE attribution. Meteor 1.21.11 AddonManager checks this field during initialization. CI now checks the packaged metadata before uploading or releasing. This hotfix has not been tested in Minecraft.

- 1.1.2: Removed local merge from the publishing path in TeamRadar.onTick. The existing receive-side sender UUID filter remains. Source-path checks confirm exactly one merge call, in the receive loop; no Minecraft runtime test has been completed. MQTT protocol and Xaero integration unchanged.

- 1.1.2 build attempt exit code: 1; see BUILD_ATTEMPT_1.1.2.log.
