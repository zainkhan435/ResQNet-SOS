import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:resqnet_flutter_ui/l10n.dart';
import 'package:resqnet_flutter_ui/main.dart';

void main() {
  testWidgets('ResQNet Flutter app renders SOS, Check-in, Disaster Mode and all 5 tabs', (WidgetTester tester) async {
    await tester.pumpWidget(const ResQNetFlutterApp());
    await tester.pumpAndSettle();

    expect(find.textContaining('SEND EMERGENCY SOS'), findsOneWidget);
    expect(find.textContaining('I AM SAFE'), findsOneWidget);
    expect(find.textContaining('Disaster Mode'), findsOneWidget);

    await tester.tap(find.text('Connect'));
    await tester.pumpAndSettle();
    expect(find.textContaining('1-to-1 Private Chat'), findsOneWidget);

    await tester.tap(find.text('Map'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Offline Disaster Map'), findsOneWidget);

    await tester.tap(find.text('Profile'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Emergency AI Guide'), findsOneWidget);
  });

  test('Multilingual catalog includes 6 supported languages', () {
    for (final code in ['en', 'hi', 'kn', 'ta', 'te', 'ml']) {
      expect(AppL10n.t(code, 'sos_btn').isNotEmpty, isTrue);
    }
  });
}
