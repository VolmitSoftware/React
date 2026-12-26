# React

React monitors Minecraft server performance and gives operators live metrics, diagnostics, in-game maps, and controls for expensive server activity. [React Web](https://react.volmitsoftware.com/) is the browser dashboard for paired servers.

## Choose a jar

| Where React runs | Jar label | Minecraft | Java |
|---|---|---|---|
| Paper, Purpur, Folia, Spigot | CraftBukkit | 26.1.2, 26.2, 26.3, 26.4.1 | 25 |
| Velocity or BungeeCord proxy | CraftBukkit | Runs on the proxy alongside separate backend installations | 25 |
| Fabric, Forge, NeoForge server or client | Matching loader and Minecraft version | 1.20.1, 1.21.1, 26.1.2, 26.2, 26.3, 26.4.1 | 17, 21, or 25 respectively |

On NeoForge 1.20.1, use the Forge 1.20.1 jar. Install one React jar per server, proxy, or client. Spigot has reduced native feature support. Dynamic View Distance and AFK View Shedding require Paper or Purpur. See the [platform notes](https://docs.volmitsoftware.com/react/14-nms-bridges-platform-notes) for feature availability.

Find release notes on [GitHub Releases](https://github.com/VolmitSoftware/React/releases). The [distribution workflow](https://github.com/VolmitSoftware/React/actions/workflows/react-distributions.yml) builds and verifies jars for each loader. Select the run for the commit you want to install.

## Install and connect

Put the jar in `plugins/` on Bukkit servers and proxies, or in `mods/` on mod loaders. Start the server to generate its config. Use `react.use` for monitoring access and `react.admin` for delegated server administration. Server operators and the console have administrative access by default.

React Web uses a local listener by default. For a remote server, configure `advertisedUrl` with an HTTPS reverse proxy or enable an outbound WSS relay before running `/react web pair`. See the [installation and connection guide](https://docs.volmitsoftware.com/react/01-installation-configuration).

## Build from source

Run Gradle with Java 25, even when building a jar for an older runtime. A `VolmLib` checkout beside this folder is used when its `volmLibVersion` is the same as in `gradle.properties` here; another version stops the build. `-PuseLocalVolmLib=false` takes the published VolmLib. Set `VOLMLIB_DIR` to the checkout's absolute path if it lives elsewhere.

```bash
git clone https://github.com/VolmitSoftware/React.git
cd React/React
./gradlew build distributions
./gradlew distributions -PincludeModDistributions=true
```

`build/distributions/` contains the selected Bukkit and proxy jar. The second command also builds, checks, and adds each loader-specific jar. For the dashboard and relay, see [React Web development](react-web/README.md).
