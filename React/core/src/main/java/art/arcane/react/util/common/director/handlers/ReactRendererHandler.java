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

package art.arcane.react.util.director.handlers;

import art.arcane.react.platform.CommandTargets;
import art.arcane.react.util.director.DirectorHosts;
import art.arcane.react.util.director.DirectorParameterHandler;
import art.arcane.volmlib.util.collection.KList;
import art.arcane.volmlib.util.director.exceptions.DirectorParsingException;

import java.util.List;
import java.util.Locale;

public class ReactRendererHandler implements DirectorParameterHandler<CommandTargets.ReactRenderer> {
  @Override
  public KList<CommandTargets.ReactRenderer> getPossibilities() {
    KList<CommandTargets.ReactRenderer> options = new KList<>();
    for (String id : DirectorHosts.command().rendererIds()) {
      options.add(new CommandTargets.ReactRenderer(id));
    }
    return options;
  }

  @Override
  public String toString(CommandTargets.ReactRenderer renderer) {
    return renderer.getId();
  }

  @Override
  public CommandTargets.ReactRenderer parse(String in, boolean force) throws DirectorParsingException {
    String wanted = in == null ? "" : in.trim();
    KList<CommandTargets.ReactRenderer> options = getPossibilities();
    CommandTargets.ReactRenderer match = pick(options, wanted);
    if (match == null && wanted.equalsIgnoreCase(getRandomDefault())) {
      return new CommandTargets.ReactRenderer(getRandomDefault());
    }
    if (match == null) {
      throw new DirectorParsingException("Unable to find Renderer \"" + in + "\"");
    }
    return match;
  }

  /**
   * The renderer {@code wanted} names: an exact id, else the one id that starts with it, else the one id that contains
   * it, ignoring case. Null when none or several match.
   */
  static CommandTargets.ReactRenderer pick(List<CommandTargets.ReactRenderer> options, String wanted) {
    String needle = wanted.toLowerCase(Locale.ROOT);
    if (needle.isEmpty()) {
      return null;
    }
    CommandTargets.ReactRenderer prefix = null;
    int prefixes = 0;
    CommandTargets.ReactRenderer partial = null;
    int partials = 0;
    for (CommandTargets.ReactRenderer option : options) {
      String id = option.getId().toLowerCase(Locale.ROOT);
      if (id.equals(needle)) {
        return option;
      }
      if (id.startsWith(needle)) {
        prefix = option;
        prefixes++;
      } else if (id.contains(needle)) {
        partial = option;
        partials++;
      }
    }
    if (prefixes == 1) {
      return prefix;
    }
    return prefixes == 0 && partials == 1 ? partial : null;
  }

  @Override
  public boolean supports(Class<?> type) {
    return type.equals(CommandTargets.ReactRenderer.class);
  }

  @Override
  public String getRandomDefault() {
    return "unknown";
  }
}
