/*
 *  Copyright (c) 2016-2025 Arcane Arts (Volmit Software)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 *
 */

package art.arcane.react.api.web;

import art.arcane.react.util.project.config.ConfigDescription;
import art.arcane.react.util.project.config.ConfigDoc;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigDescription("Embedded HTTP/WebSocket management API configuration for React. Changes apply automatically when web.toml is saved.")
public class WebConfiguration {

  public static final String DEFAULT_APP_URL = "https://react.volmitsoftware.com";
  public static final String DEFAULT_RELAY_URL = "wss://gloss-relay-437930007071.us-central1.run.app/react";
  public static final List<String> DEFAULT_ALLOWED_ORIGINS = List.of(
      "https://react.volmitsoftware.com",
      "https://react-web-plugin.web.app",
      "https://react-web-plugin.firebaseapp.com"
  );

  @ConfigDoc(value = "Enables the embedded web listener.", impact = "React opens the authenticated API by default. Set false to bind no HTTP or WebSocket listener.")
  private boolean listenerEnabled = true;

  @ConfigDoc(value = "IP address the web listener binds to.", impact = "Loopback is the default for local access, a same-host reverse proxy, or the outbound relay. Set a specific private interface when a proxy or network peer on another host needs access.")
  private String listenAddress = "127.0.0.1";

  @ConfigDoc(value = "Preferred TCP port for the web server.", impact = "If this port is occupied, React tries the next 99 ports in order and uses the actual bound port for relay loopback and generated direct URLs when advertisedUrl is empty. Saving web.toml restarts the listener automatically.")
  private int port = 9696;

  @ConfigDoc(value = "Public base URL advertised to direct API clients.", impact = "Set this to the HTTPS URL of a reverse proxy when the listener is exposed beyond localhost. React's embedded listener remains HTTP-only. Changes apply automatically when web.toml is saved.")
  private String advertisedUrl = "";

  @ConfigDoc(value = "Browser origins that may use the direct listener.", impact = "Each entry is an origin: scheme, host and port, with no path; plain http only on loopback. A page from any other origin is refused with origin_not_allowed. Requests without an Origin, such as the relay's, are not affected.")
  private List<String> allowedOrigins = new ArrayList<>(DEFAULT_ALLOWED_ORIGINS);

  @ConfigDoc(value = "Address of React Web that pairing links open.", impact = "Change it to a React Web you host yourself, and add its origin to allowedOrigins.")
  private String appUrl = DEFAULT_APP_URL;

  @ConfigDoc(value = "Name React Web shows for this server.", impact = "Empty uses the first line of the MOTD, or the server folder name when the MOTD is the vanilla default.")
  private String serverName = "";

  @ConfigDoc(value = "Days a pairing lasts without use.", impact = "Each use starts the time again. /react web pair expires= overrides it for one link. 1 to 365.")
  private int tokenDays = 7;

  @ConfigDoc(value = "Requires a valid auth token for read-only HTTP endpoints.", impact = "When true, unauthenticated GET requests are rejected with 401. Set to false only in fully trusted network environments.")
  private boolean requireTokenForReads = true;

  @ConfigDoc(value = "The relay: lets a browser reach this server without an open port.", impact = "React connects out to it at the first /react web pair, and at each start while a browser is paired. A server nobody paired never contacts it.")
  private Relay relay = new Relay();

  @ConfigDoc(value = "On a backend server: the React Web address of your Velocity or BungeeCord proxy, such as http://10.0.0.5:9696.", impact = "With networkSecret set, this server registers with the proxy every 15 seconds so the proxy's React Web shows its full dashboard. The proxy must reach this server's web listener. Empty keeps the server out of the network.")
  private String networkProxyUrl = "";

  @ConfigDoc(value = "The network key shared by the proxy and its backends.", impact = "React on the proxy writes a new key here on first start; copy it into networkSecret on every backend. Registrations are encrypted and signed with it. Change it on the proxy and every backend to lock out old copies.")
  private String networkSecret = "";

  @ConfigDoc(value = "On a backend server: its name in the proxy's server list.", impact = "Empty matches this server by its game port, which is enough unless two backends share a port on different hosts.")
  private String networkServerName = "";

  @ConfigDoc(value = "Milliseconds between profiler samples when a start does not choose one.", impact = "1 to 1000. Lower values catch shorter calls but cost the server thread more.")
  private int profilerIntervalMs = 10;

  @ConfigDoc(value = "Seconds before a running profiler stops itself when a start does not choose a limit.", impact = "1 to 3600. The profiler never runs longer than an hour.")
  private int profilerMaxSeconds = 600;

  @ConfigDoc(value = "Profile and heatmap snapshots kept in the snapshots folder.", impact = "1 to 1000. Taking a snapshot past the limit deletes the oldest ones.")
  private int snapshotRetention = 50;

  @ConfigDoc(value = "The React client mod: its HUD and in-game panels for players who have it.", impact = "Players without the mod see the usual action bar monitor whatever this says.")
  private Client client = new Client();

  @Data
  @ConfigDescription("The outbound connection to the relay.")
  public static class Relay {
    @ConfigDoc(value = "Connects this server to the relay.", impact = "Pairing links then carry the relay's address. False leaves advertisedUrl, or a browser on this machine.")
    private boolean enabled = true;

    @ConfigDoc(value = "Address of the relay, a wss:// URL without /agent.", impact = "VolmitSoftware runs the default one. Whoever runs a relay can read what passes through it, so name your own here if you host one.")
    private String url = DEFAULT_RELAY_URL;
  }

  @Data
  @ConfigDescription("Players with the React client mod installed.")
  public static class Client {
    @ConfigDoc(value = "Lets players with the React client mod connect to this server.", impact = "False answers no client, and every player keeps the action bar monitor.")
    private boolean enabled = true;

    @ConfigDoc(value = "Streams monitor values to the client's HUD.", impact = "False leaves clients without a HUD; their action bar monitor stays on.")
    private boolean hud = true;

    @ConfigDoc(value = "Lets the client open React's panels, which read the same API as React Web.", impact = "False closes the panels. Players need react.use; react.client.operator and react.client.admin unlock more.")
    private boolean panels = true;

    @ConfigDoc(value = "Lets the client's panels change things: toggles, actions, the profiler and snapshots.", impact = "False keeps the panels read-only for everyone, operators and admins included.")
    private boolean mutations = true;

    @ConfigDoc(value = "Shortest time between two HUD updates to one player, in milliseconds.", impact = "50 to 10000. A client asking for faster updates gets this.")
    private int minHudPeriodMs = 250;

    @ConfigDoc(value = "HUD bytes per second one player may receive, averaged over 10 seconds.", impact = "256 to 1048576. Past it the player's updates slow down until they fit again.")
    private int maxBytesPerSecond = 2048;

    @ConfigDoc(value = "Map view bytes per second one player may receive.", impact = "4096 to 4194304. Open map views update less often past it.")
    private int mapsMaxBytesPerSecond = 65536;
  }
}
