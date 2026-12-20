import 'package:flutter/material.dart';

class ResQNetColors {
  // Light surface hierarchy (Apple Health / Airbnb clean alabaster)
  static const Color lightCanvas = Color(0xFFF6F7FA);
  static const Color lightSurface = Color(0xFFFFFFFF);
  static const Color lightSubtle = Color(0xFFF0F2F6);
  static const Color lightBorder = Color(0xFFE5E8EF);
  static const Color lightTextPrimary = Color(0xFF0F172A);
  static const Color lightTextSecondary = Color(0xFF5B6475);
  static const Color lightTextMuted = Color(0xFF8C95A6);

  // Dark surface hierarchy (OLED obsidian)
  static const Color darkCanvas = Color(0xFF0B0E14);
  static const Color darkSurface = Color(0xFF141923);
  static const Color darkSubtle = Color(0xFF1C2331);
  static const Color darkBorder = Color(0xFF252E3F);
  static const Color darkTextPrimary = Color(0xFFF8FAFC);
  static const Color darkTextSecondary = Color(0xFFA0AEC0);
  static const Color darkTextMuted = Color(0xFF6E7A8D);

  // Restrained functional semantic accents
  static const Color cobalt = Color(0xFF2563EB);
  static const Color cobaltDark = Color(0xFF60A5FA);
  static const Color indigo = Color(0xFF4F46E5);

  static const Color emergencyRed = Color(0xFFDC2626);
  static const Color emergencyRedSoft = Color(0xFFFEF2F2);
  static const Color emergencyRedDarkSoft = Color(0xFF3A1416);

  static const Color directAmber = Color(0xFFD97706);
  static const Color directAmberSoft = Color(0xFFFFFBEB);
  static const Color directAmberDarkSoft = Color(0xFF36260B);

  static const Color safeGreen = Color(0xFF059669);
  static const Color safeGreenSoft = Color(0xFFECFDF5);
  static const Color safeGreenDarkSoft = Color(0xFF0D2E22);

  // Official ResQNet Identity Palette (Welcome / Auth / Onboarding)
  static const Color midnightNavy = Color(0xFF101827);
  static const Color electricBlue = Color(0xFF3978F6);
  static const Color warmWhite = Color(0xFFF5F5F0);
  static const Color emergencyCoral = Color(0xFFF16B61);
  static const Color emerald = Color(0xFF40C99A);
  static const Color slate = Color(0xFF687386);
}

class ResQNetSpacing {
  static const double xs = 4;
  static const double sm = 8;
  static const double md = 12;
  static const double base = 16;
  static const double lg = 20;
  static const double xl = 28;
}

class ResQNetRadius {
  static const double sm = 10;
  static const double md = 14;
  static const double lg = 18;
  static const double xl = 24;
  static const double pill = 999;
}

class ResQNetMotion {
  static const Duration quick = Duration(milliseconds: 140);
  static const Duration normal = Duration(milliseconds: 220);
  static const Duration smooth = Duration(milliseconds: 300);
  static const Duration gentle = Duration(milliseconds: 380);
  static const Curve easeOut = Curves.easeOutCubic;
  static const Curve springSoft = Curves.easeOutBack;

  static Duration of(BuildContext context, Duration base) {
    final reduced = MediaQuery.maybeDisableAnimationsOf(context) ?? false;
    return reduced ? Duration.zero : base;
  }

  static bool isReduced(BuildContext context) =>
      MediaQuery.maybeDisableAnimationsOf(context) ?? false;
}

class ResQNetThemeData {
  static ThemeData light() {
    final base = ColorScheme.fromSeed(
      seedColor: ResQNetColors.cobalt,
      brightness: Brightness.light,
      surface: ResQNetColors.lightSurface,
    );
    return ThemeData(
      useMaterial3: true,
      brightness: Brightness.light,
      colorScheme: base.copyWith(
        primary: ResQNetColors.cobalt,
        secondary: ResQNetColors.indigo,
        surface: ResQNetColors.lightSurface,
        onSurface: ResQNetColors.lightTextPrimary,
        surfaceContainerHighest: ResQNetColors.lightSubtle,
        outlineVariant: ResQNetColors.lightBorder,
        error: ResQNetColors.emergencyRed,
      ),
      scaffoldBackgroundColor: ResQNetColors.lightCanvas,
      dividerColor: ResQNetColors.lightBorder,
      textTheme: const TextTheme(
        headlineMedium: TextStyle(fontSize: 26, fontWeight: FontWeight.w700, letterSpacing: -0.6, height: 1.18, color: ResQNetColors.lightTextPrimary),
        titleLarge: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, letterSpacing: -0.4, height: 1.22, color: ResQNetColors.lightTextPrimary),
        titleMedium: TextStyle(fontSize: 16, fontWeight: FontWeight.w600, letterSpacing: -0.2, height: 1.25, color: ResQNetColors.lightTextPrimary),
        bodyLarge: TextStyle(fontSize: 15, fontWeight: FontWeight.w400, height: 1.4, color: ResQNetColors.lightTextPrimary),
        bodyMedium: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w400, height: 1.4, color: ResQNetColors.lightTextSecondary),
        labelLarge: TextStyle(fontSize: 14, fontWeight: FontWeight.w600, letterSpacing: 0.0),
        labelSmall: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, letterSpacing: 0.1),
      ),
      cardTheme: CardThemeData(
        elevation: 0,
        margin: EdgeInsets.zero,
        color: ResQNetColors.lightSurface,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(ResQNetRadius.lg),
          side: const BorderSide(color: ResQNetColors.lightBorder, width: 1),
        ),
      ),
      appBarTheme: const AppBarTheme(
        elevation: 0,
        scrolledUnderElevation: 0,
        backgroundColor: ResQNetColors.lightCanvas,
        foregroundColor: ResQNetColors.lightTextPrimary,
        centerTitle: false,
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: ResQNetColors.lightSubtle,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(ResQNetRadius.md),
          borderSide: BorderSide.none,
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(ResQNetRadius.md),
          borderSide: const BorderSide(color: ResQNetColors.cobalt, width: 1.4),
        ),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      ),
      navigationBarTheme: const NavigationBarThemeData(
        height: 66,
        backgroundColor: ResQNetColors.lightSurface,
        indicatorColor: Color(0xFFEFF4FF),
        elevation: 0,
        labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
      ),
    );
  }

  static ThemeData dark() {
    final base = ColorScheme.fromSeed(
      seedColor: ResQNetColors.cobaltDark,
      brightness: Brightness.dark,
      surface: ResQNetColors.darkSurface,
    );
    return ThemeData(
      useMaterial3: true,
      brightness: Brightness.dark,
      colorScheme: base.copyWith(
        primary: ResQNetColors.cobaltDark,
        secondary: const Color(0xFF818CF8),
        surface: ResQNetColors.darkSurface,
        onSurface: ResQNetColors.darkTextPrimary,
        surfaceContainerHighest: ResQNetColors.darkSubtle,
        outlineVariant: ResQNetColors.darkBorder,
        error: const Color(0xFFF87171),
      ),
      scaffoldBackgroundColor: ResQNetColors.darkCanvas,
      dividerColor: ResQNetColors.darkBorder,
      textTheme: const TextTheme(
        headlineMedium: TextStyle(fontSize: 26, fontWeight: FontWeight.w700, letterSpacing: -0.6, height: 1.18, color: ResQNetColors.darkTextPrimary),
        titleLarge: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, letterSpacing: -0.4, height: 1.22, color: ResQNetColors.darkTextPrimary),
        titleMedium: TextStyle(fontSize: 16, fontWeight: FontWeight.w600, letterSpacing: -0.2, height: 1.25, color: ResQNetColors.darkTextPrimary),
        bodyLarge: TextStyle(fontSize: 15, fontWeight: FontWeight.w400, height: 1.4, color: ResQNetColors.darkTextPrimary),
        bodyMedium: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w400, height: 1.4, color: ResQNetColors.darkTextSecondary),
        labelLarge: TextStyle(fontSize: 14, fontWeight: FontWeight.w600),
        labelSmall: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600),
      ),
      cardTheme: CardThemeData(
        elevation: 0,
        margin: EdgeInsets.zero,
        color: ResQNetColors.darkSurface,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(ResQNetRadius.lg),
          side: const BorderSide(color: ResQNetColors.darkBorder, width: 1),
        ),
      ),
      appBarTheme: const AppBarTheme(
        elevation: 0,
        scrolledUnderElevation: 0,
        backgroundColor: ResQNetColors.darkCanvas,
        foregroundColor: ResQNetColors.darkTextPrimary,
        centerTitle: false,
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: ResQNetColors.darkSubtle,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(ResQNetRadius.md),
          borderSide: BorderSide.none,
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(ResQNetRadius.md),
          borderSide: const BorderSide(color: ResQNetColors.cobaltDark, width: 1.4),
        ),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      ),
      navigationBarTheme: const NavigationBarThemeData(
        height: 66,
        backgroundColor: ResQNetColors.darkSurface,
        indicatorColor: Color(0xFF1E293B),
        elevation: 0,
        labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
      ),
    );
  }
}
