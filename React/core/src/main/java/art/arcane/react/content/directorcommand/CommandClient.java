package art.arcane.react.content.directorcommand;

import art.arcane.react.client.server.ClientUiService;
import art.arcane.react.localization.ReactLanguage;
import art.arcane.react.localization.catalog.CommandMessages;
import art.arcane.react.util.director.DirectorExecutor;
import art.arcane.react.util.plugin.VolmitSender;
import art.arcane.volmlib.util.director.DirectorOrigin;
import art.arcane.volmlib.util.director.annotations.Director;
import art.arcane.volmlib.util.format.Form;
import art.arcane.volmlib.util.localization.MessageArgument;

import java.util.Locale;

/** {@code /react client status}: who is connected with the React client mod and what it costs. */
@Director(
    name = "client",
    origin = DirectorOrigin.BOTH,
    description = "Players connected with the React client mod",
    descriptionKey = "command.description.client"
)
public class CommandClient implements DirectorExecutor {
  @Director(
      name = "status",
      description = "Show the React client sessions and their traffic",
      descriptionKey = "command.description.client.status"
  )
  public void status() {
    VolmitSender sender = sender();
    ClientUiService service = ClientUiService.current();
    if (service == null) {
      ReactLanguage.sendPrefixed(sender, CommandMessages.CLIENT_NOT_RUNNING);
      return;
    }
    ClientUiService.Status status = service.status();
    ReactLanguage.sendPrefixed(sender, CommandMessages.CLIENT_STATUS,
        MessageArgument.untrusted("state", ReactLanguage.plain(status.enabled() ? CommandMessages.CLIENT_ON : CommandMessages.CLIENT_OFF)),
        MessageArgument.untrusted("count", status.sessions().size()),
        MessageArgument.untrusted("rate", Form.memSize(status.bytesPerSecond(), 1)),
        MessageArgument.untrusted("requests", status.requests()));
    for (ClientUiService.SessionStatus session : status.sessions()) {
      ReactLanguage.sendPrefixed(sender, CommandMessages.CLIENT_SESSION,
          MessageArgument.untrusted("name", session.name()),
          MessageArgument.untrusted("role", session.role().name().toLowerCase(Locale.ROOT)),
          MessageArgument.untrusted("samplers", session.samplers()),
          MessageArgument.untrusted("period", session.periodMs()),
          MessageArgument.untrusted("rate", Form.memSize(session.hudBytesPerSecond(), 1)),
          MessageArgument.untrusted("requests", session.requests()),
          MessageArgument.untrusted("actionbar", ReactLanguage.plain(session.replaceVanilla() ? CommandMessages.CLIENT_OFF : CommandMessages.CLIENT_ON)));
    }
  }
}
