library;

import 'dart:convert';
import 'dart:io';

import 'package:react_web/localization/reactor_locale.dart';
import 'package:react_web/localization/reactor_text.dart';
import 'package:react_web/localization/text/shared_text.dart';
import 'package:test/test.dart';

import '../../tool/catalog_checks.dart';

const CatalogFolders _folders = CatalogFolders();

/// The published catalog of [locale]: its areas in one object.
Map<String, Object?> _merged(String locale) => <String, Object?>{
  for (final String area in reactorTextAreas.keys)
    ...jsonDecode(_folders.catalog(locale, area).readAsStringSync())
        as Map<String, Object?>,
};

void main() {
  for (final String area in reactorTextAreas.keys) {
    test('$area is complete in every language', () {
      expect(catalogProblems(_folders, area), isEmpty);
    });
  }

  test('the areas share no key', () {
    expect(ReactorLocalizations.validateDefinitions(), isNull);
  });

  test('the page accepts every published catalog', () {
    for (final String locale in reactorSupportedLocales) {
      expect(
        ReactorLocalizations().installCatalog(jsonEncode(_merged(locale))),
        isNull,
        reason: locale,
      );
    }
  });

  test('every language has an install manifest of its own', () {
    expect(manifestProblems(_folders), isEmpty);
  });

  test('words with two meanings have the right one', () {
    for (final String locale in reactorSupportedLocales) {
      final Map<String, Object?> catalog = _merged(locale);
      for (final MapEntry<String, Map<String, String>> term in _terms.entries) {
        if (!catalog.containsKey(term.key)) continue;
        expect(
          catalog[term.key],
          term.value[locale],
          reason: '$locale: ${term.key}',
        );
      }
      for (final MapEntry<String, String> friend
          in (_falseFriends[locale] ?? const <String, String>{}).entries) {
        expect(
          catalog[friend.key],
          isNot(friend.value),
          reason: '$locale: ${friend.key}',
        );
      }
    }
  });

  group('translationProblem', () {
    String? problem(String value, {String locale = 'de_DE'}) =>
        translationProblem(SharedText.ageMinutes, locale, value);

    test('accepts a translation with the same placeholder', () {
      expect(problem('vor {value} Minuten'), isNull);
    });

    test('names what a translation got wrong', () {
      expect(problem(' '), contains('must not be empty'));
      expect(problem('vor {wert} min'), contains('placeholders'));
      expect(problem('{value} {value}'), contains('repeats a placeholder'));
      expect(problem('{value} мин'), contains('another writing system'));
      expect(problem('{value} мин', locale: 'ru_RU'), isNull);
      expect(problem('{value} min ('), contains('brackets'));
      expect(problem('{value} min min min'), contains('repeats itself'));
      expect(problem('{value} ${'x' * 400}'), contains('too long'));
    });
  });

  test('a folder with mistakes reports each of them', () {
    final Directory folder = Directory.systemTemp.createTempSync('catalogs');
    addTearDown(() => folder.deleteSync(recursive: true));
    final CatalogFolders folders = CatalogFolders(
      languages: '${folder.path}/languages',
      sameAsEnglish: '${folder.path}/names',
    );
    final Map<String, String> english = <String, String>{
      for (final ReactorText text in reactorTextAreas['watch']!)
        text.key: text.english,
    };
    folders.names('watch')
      ..createSync(recursive: true)
      ..writeAsStringSync('{"*": ["gone.key"]}');
    for (final String locale in <String>['en_US', 'de_DE']) {
      folders.catalog(locale, 'watch').createSync(recursive: true);
    }
    folders
        .catalog('en_US', 'watch')
        .writeAsStringSync(
          jsonEncode(<String, String>{...english, english.keys.first: 'Old'}),
        );
    folders
        .catalog('de_DE', 'watch')
        .writeAsStringSync(jsonEncode(<String, String>{'unknown.key': 'x'}));

    final List<String> problems = catalogProblems(folders, 'watch');

    expect(problems, contains(contains('gone.key')));
    expect(problems, contains(contains('differs from the enum')));
    expect(problems, contains(contains('unknown.key is not a text')));
    expect(problems, contains(contains('no ${english.keys.last}')));
    expect(problems, contains(contains('fr_FR/watch.json: missing')));
  });
}

const Map<String, Map<String, String>> _terms = <String, Map<String, String>>{
  'status.live': <String, String>{
    'en_US': "Online",
    'de_DE': "Online",
    'es_ES': "En línea",
    'fi_FI': "Verkossa",
    'fr_FR': "En ligne",
    'he_IL': "מקוון",
    'it_IT': "Online",
    'ja-JP': "オンライン",
    'ko_KR': "온라인",
    'lt_LT': "Veikia",
    'nl_NL': "Online",
    'pl_PL': "Online",
    'pt_PT': "Online",
    'ru_RU': "В сети",
    'tr_TR': "Çevrimiçi",
    'vi_VI': "Trực tuyến",
    'zh_CN': "在线",
    'zh_TW': "線上",
  },
  'shell.all_servers': <String, String>{
    'en_US': "All servers",
    'de_DE': "Alle Server",
    'es_ES': "Todos los servidores",
    'fi_FI': "Kaikki palvelimet",
    'fr_FR': "Tous les serveurs",
    'he_IL': "כל השרתים",
    'it_IT': "Tutti i server",
    'ja-JP': "すべてのサーバー",
    'ko_KR': "모든 서버",
    'lt_LT': "Visi serveriai",
    'nl_NL': "Alle servers",
    'pl_PL': "Wszystkie serwery",
    'pt_PT': "Todos os servidores",
    'ru_RU': "Все серверы",
    'tr_TR': "Tüm sunucular",
    'vi_VI': "Tất cả máy chủ",
    'zh_CN': "所有服务器",
    'zh_TW': "所有伺服器",
  },
  'screen.internals.jobs': <String, String>{
    'en_US': "Jobs",
    'de_DE': "Hintergrundaufgaben",
    'es_ES': "Tareas en segundo plano",
    'fi_FI': "Taustatehtävät",
    'fr_FR': "Tâches en arrière-plan",
    'he_IL': "משימות רקע",
    'it_IT': "Attività in background",
    'ja-JP': "バックグラウンドタスク",
    'ko_KR': "백그라운드 작업",
    'lt_LT': "Foninės užduotys",
    'nl_NL': "Achtergrondtaken",
    'pl_PL': "Zadania w tle",
    'pt_PT': "Tarefas em segundo plano",
    'ru_RU': "Фоновые задачи",
    'tr_TR': "Arka plan görevleri",
    'vi_VI': "Tác vụ nền",
    'zh_CN': "后台任务",
    'zh_TW': "背景任務",
  },
  'screen.worlds.title': <String, String>{
    'en_US': "Worlds",
    'de_DE': "Welten",
    'es_ES': "Mundos",
    'fi_FI': "Maailmat",
    'fr_FR': "Mondes",
    'he_IL': "עולמות",
    'it_IT': "Mondi",
    'ja-JP': "ワールド",
    'ko_KR': "세계",
    'lt_LT': "Pasauliai",
    'nl_NL': "Werelden",
    'pl_PL': "Światy",
    'pt_PT': "Mundos",
    'ru_RU': "Миры",
    'tr_TR': "Dünyalar",
    'vi_VI': "Thế giới",
    'zh_CN': "世界",
    'zh_TW': "世界",
  },
  'common.players': <String, String>{
    'en_US': "Players",
    'de_DE': "Spieler",
    'es_ES': "Jugadores",
    'fi_FI': "Pelaajat",
    'fr_FR': "Joueurs",
    'he_IL': "שחקנים",
    'it_IT': "Giocatori",
    'ja-JP': "プレイヤー",
    'ko_KR': "플레이어",
    'lt_LT': "Žaidėjai",
    'nl_NL': "Spelers",
    'pl_PL': "Gracze",
    'pt_PT': "Jogadores",
    'ru_RU': "Игроки",
    'tr_TR': "Oyuncular",
    'vi_VI': "Người chơi",
    'zh_CN': "玩家",
    'zh_TW': "玩家",
  },
  'common.entities': <String, String>{
    'en_US': "Entities",
    'de_DE': "Entitäten",
    'es_ES': "Entidades",
    'fi_FI': "Entiteetit",
    'fr_FR': "Entités",
    'he_IL': "ישויות",
    'it_IT': "Entità",
    'ja-JP': "エンティティ",
    'ko_KR': "엔티티",
    'lt_LT': "Esybės",
    'nl_NL': "Entiteiten",
    'pl_PL': "Byty",
    'pt_PT': "Entidades",
    'ru_RU': "Сущности",
    'tr_TR': "Varlıklar",
    'vi_VI': "Thực thể",
    'zh_CN': "实体",
    'zh_TW': "實體",
  },
  'common.chunks': <String, String>{
    'en_US': "Chunks",
    'de_DE': "Chunks",
    'es_ES': "Chunks",
    'fi_FI': "Lohkot",
    'fr_FR': "Chunks",
    'he_IL': "חלקי עולם",
    'it_IT': "Chunk",
    'ja-JP': "チャンク",
    'ko_KR': "청크",
    'lt_LT': "Pasaulio dalys",
    'nl_NL': "Chunks",
    'pl_PL': "Chunki",
    'pt_PT': "Chunks",
    'ru_RU': "Чанки",
    'tr_TR': "Chunk'lar",
    'vi_VI': "Chunk",
    'zh_CN': "区块",
    'zh_TW': "區塊",
  },
  'common.hoppers': <String, String>{
    'en_US': "Hoppers",
    'de_DE': "Trichter",
    'es_ES': "Tolvas",
    'fi_FI': "Suppilot",
    'fr_FR': "Entonnoirs",
    'he_IL': "משפכים",
    'it_IT': "Tramogge",
    'ja-JP': "ホッパー",
    'ko_KR': "호퍼",
    'lt_LT': "Piltuvai",
    'nl_NL': "Trechters",
    'pl_PL': "Leje",
    'pt_PT': "Funis",
    'ru_RU': "Воронки",
    'tr_TR': "Huniler",
    'vi_VI': "Phễu",
    'zh_CN': "漏斗",
    'zh_TW': "漏斗",
  },
  'screen.governors.title': <String, String>{
    'en_US': "Governors",
    'de_DE': "Lastregler",
    'es_ES': "Reguladores de carga",
    'fi_FI': "Kuormansäätimet",
    'fr_FR': "Régulateurs de charge",
    'he_IL': "וסתי עומס",
    'it_IT': "Regolatori di carico",
    'ja-JP': "負荷ガバナー",
    'ko_KR': "부하 조절기",
    'lt_LT': "Apkrovos reguliatoriai",
    'nl_NL': "Belastingsregelaars",
    'pl_PL': "Regulatory obciążenia",
    'pt_PT': "Reguladores de carga",
    'ru_RU': "Регуляторы нагрузки",
    'tr_TR': "Yük regülatörleri",
    'vi_VI': "Bộ điều chỉnh tải",
    'zh_CN': "负载调节器",
    'zh_TW': "負載調節器",
  },
};

const Map<String, Map<String, String>> _falseFriends =
    <String, Map<String, String>>{
      'de_DE': <String, String>{
        'screen.actions.recent_executions': 'Aktuelle Hinrichtungen',
        'screen.config_editor.applying_short': 'Bewerben…',
        'chart.awaiting_samples': 'Warten auf Proben',
      },
      'es_ES': <String, String>{'screen.environment.title': 'Medio ambiente'},
      'fi_FI': <String, String>{
        'screen.actions.recent_executions': 'Viimeaikaiset teloitukset',
        'screen.config_editor.applying_short': 'Haetaan…',
      },
      'fr_FR': <String, String>{
        'screen.config_editor.applying_short': 'Candidature…',
      },
      'he_IL': <String, String>{
        'screen.actions.recent_executions': 'הוצאות להורג אחרונות',
        'screen.config_editor.applying_short': 'מגיש בקשה...',
      },
      'it_IT': <String, String>{'screen.comparison.metric': 'Metrico'},
      'ja-JP': <String, String>{
        'screen.actions.recent_executions': '最近の執行',
        'screen.config_editor.applying_short': '申請中…',
      },
      'ko_KR': <String, String>{
        'screen.actions.recent_executions': '최근 처형',
        'screen.config_editor.applying_short': '신청 중…',
      },
      'lt_LT': <String, String>{
        'screen.logs.title': 'Rąstai',
        'screen.actions.recent_executions': 'Naujausi egzekucijos',
      },
      'nl_NL': <String, String>{
        'chart.awaiting_samples': 'In afwachting van monsters',
        'screen.comparison.metric': 'Metrisch',
      },
      'pl_PL': <String, String>{
        'screen.actions.recent_executions': 'Ostatnie egzekucje',
        'screen.comparison.metric': 'Metryczne',
      },
      'ru_RU': <String, String>{
        'screen.actions.recent_executions': 'Недавние казни',
        'screen.environment.title': 'Окружающая среда',
      },
      'tr_TR': <String, String>{
        'screen.actions.recent_executions': 'Son İnfazlar',
        'screen.config_editor.applying_short': 'Başvuruluyor…',
      },
      'vi_VI': <String, String>{'alert.memory_pressure': 'Áp lực trí nhớ'},
      'zh_CN': <String, String>{
        'screen.actions.recent_executions': '最近的处决',
        'screen.config_editor.applying_short': '正在申请…',
        'screen.comparison.metric': '公制',
        'screen.add_server.direct_host': '直接主办',
        'chart.awaiting_samples': '等待样品',
      },
      'zh_TW': <String, String>{
        'screen.actions.recent_executions': '最近的處決',
        'screen.config_editor.applying_short': '正在申請…',
        'screen.comparison.metric': '公制',
        'screen.add_server.direct_host': '直接主辦',
        'chart.awaiting_samples': '等待樣品',
      },
    };
