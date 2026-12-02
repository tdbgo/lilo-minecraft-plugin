# Third-party notices

The MIT license in `LICENSE` applies only to LILO source, tests,
documentation, and resources owned by Playcity. Third-party components remain
subject to their respective upstream licenses and notices.

## Runtime dependencies bundled in the plugin JAR

| Component | Use | License | Distribution |
|---|---|---|---|
| bStats Bukkit and Base 3.2.1 | Standard usage metrics under `com.playcity.lilo.lib.bstats` | MIT | Bundled in the LILO JAR |
| Gson 2.14.0 | Relocated JSON serializer under `com.playcity.lilo.lib.gson` | Apache-2.0 | Bundled in the LILO JAR |

The bStats MIT license and copyright notice are included at
`licenses/BSTATS-LICENSE.txt` and `META-INF/licenses/BSTATS-LICENSE.txt`.

Gson is Copyright 2008 Google Inc. Its Apache License 2.0 text is retained at
`licenses/GSON-LICENSE.txt` in the source distribution and at
`META-INF/licenses/GSON-LICENSE.txt` in the plugin JAR.

## Provided, build, and test dependencies

These components are not bundled in the LILO plugin JAR.

| Component | Use | License | Distribution |
|---|---|---|---|
| Paper API 26.3 | Compile-time API; provided by the Paper server | GPL-3.0, with separately stated MIT terms for listed Paper contributions | Not bundled |
| Error Prone annotations 2.48.0 | Transitive compile-time annotations from Gson | Apache-2.0 | Not bundled |
| JUnit Jupiter 6.0.3 | Tests | EPL-2.0 | Not bundled |
| Mockito Core 5.23.0 | Tests | MIT | Not bundled |
| Maven Wrapper 3.2.0 | Build bootstrap scripts and wrapper JAR | Apache-2.0 | Included in the source repository, not the plugin JAR |

The Maven Wrapper JAR retains its upstream `META-INF/LICENSE` and
`META-INF/NOTICE`. A copy of its NOTICE is also available at
`licenses/MAVEN-WRAPPER-NOTICE.txt`.

Upstream projects:

- https://github.com/Bastian/bStats-Metrics
- https://github.com/google/gson
- https://github.com/PaperMC/Paper
- https://github.com/google/error-prone
- https://github.com/junit-team/junit-framework
- https://github.com/mockito/mockito
- https://github.com/apache/maven-wrapper
