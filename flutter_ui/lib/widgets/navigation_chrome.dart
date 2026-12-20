import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../theme/resqnet_theme.dart';
import 'interactions.dart';

/// 1 & 9. Shrinking Header + Collapsing Page Title — large display header that
/// smoothly contracts into a crisp pinned compact toolbar title on scroll.
class ResQNetSliverHeader extends StatelessWidget {
  final String title;
  final String? subtitle;
  final Widget? leading;
  final List<Widget>? actions;
  final double expandedHeight;

  const ResQNetSliverHeader({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.actions,
    this.expandedHeight = 104,
  });

  @override
  Widget build(BuildContext context) {
    final bg = Theme.of(context).scaffoldBackgroundColor;
    final dark = Theme.of(context).brightness == Brightness.dark;
    final titleColor = dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary;
    final subColor = dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary;

    return SliverAppBar(
      pinned: true,
      elevation: 0,
      scrolledUnderElevation: 0,
      backgroundColor: bg,
      surfaceTintColor: Colors.transparent,
      expandedHeight: expandedHeight,
      leading: leading,
      actions: actions,
      flexibleSpace: LayoutBuilder(
        builder: (ctx, constraints) {
          final topPad = MediaQuery.paddingOf(ctx).top;
          final collapsedH = kToolbarHeight + topPad;
          final maxH = expandedHeight + topPad;
          final t = ((constraints.maxHeight - collapsedH) / (maxH - collapsedH)).clamp(0.0, 1.0);
          final leftPad = leading != null ? 56.0 : 16.0;
          final fontSize = 18.0 + (t * 8.0);

          return FlexibleSpaceBar(
            titlePadding: EdgeInsets.only(
              left: leftPad + ((1.0 - t) * 0.0) - (t * (leading != null ? 40.0 : 0.0)),
              right: 16,
              bottom: 12 + (t * 4.0),
            ),
            title: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontSize: fontSize,
                    fontWeight: FontWeight.w700,
                    letterSpacing: -0.5,
                    color: titleColor,
                  ),
                ),
                if (subtitle != null && t > 0.25)
                  Opacity(
                    opacity: ((t - 0.25) / 0.75).clamp(0.0, 1.0),
                    child: Text(
                      subtitle!,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        fontSize: 11.2,
                        fontWeight: FontWeight.w400,
                        letterSpacing: 0,
                        color: subColor,
                      ),
                    ),
                  ),
              ],
            ),
          );
        },
      ),
    );
  }
}

/// 2 & 5. Floating Pill Navigation with Liquid Glass & Animated Navigation Icons.
class PillNavDestination {
  final IconData icon;
  final IconData selectedIcon;
  final String label;

  const PillNavDestination({
    required this.icon,
    required this.selectedIcon,
    required this.label,
  });
}

class FloatingPillNavBar extends StatelessWidget {
  final int selectedIndex;
  final ValueChanged<int> onDestinationSelected;
  final List<PillNavDestination> destinations;

  const FloatingPillNavBar({
    super.key,
    required this.selectedIndex,
    required this.onDestinationSelected,
    required this.destinations,
  });

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    final primary = Theme.of(context).colorScheme.primary;
    final inactive = dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary;
    final pillColor = primary.withValues(alpha: dark ? 0.22 : 0.12);
    final dur = ResQNetMotion.of(context, ResQNetMotion.normal);

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(14, 0, 14, 10),
        child: LiquidGlassSurface(
          borderRadius: BorderRadius.circular(32),
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 6),
          child: SizedBox(
            height: 54,
            child: Row(
              children: List.generate(destinations.length, (idx) {
                final d = destinations[idx];
                final active = idx == selectedIndex;
                return Expanded(
                  child: Semantics(
                    button: true,
                    selected: active,
                    label: d.label,
                    child: InkWell(
                      borderRadius: BorderRadius.circular(24),
                      onTap: () {
                        if (!active) HapticFeedback.selectionClick();
                        onDestinationSelected(idx);
                      },
                      child: AnimatedContainer(
                        duration: dur,
                        curve: ResQNetMotion.easeOut,
                        margin: const EdgeInsets.symmetric(horizontal: 2),
                        decoration: BoxDecoration(
                          color: active ? pillColor : Colors.transparent,
                          borderRadius: BorderRadius.circular(24),
                        ),
                        child: Column(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            AnimatedScale(
                              scale: active ? 1.12 : 1.0,
                              duration: dur,
                              curve: ResQNetMotion.springSoft,
                              child: Icon(
                                active ? d.selectedIcon : d.icon,
                                size: 21,
                                color: active ? primary : inactive,
                              ),
                            ),
                            const SizedBox(height: 2),
                            Text(
                              d.label,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                fontSize: 10.5,
                                fontWeight: active ? FontWeight.w700 : FontWeight.w500,
                                color: active ? primary : inactive,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                );
              }),
            ),
          ),
        ),
      ),
    );
  }
}

/// 3. Expandable Action Menu FAB — compact button that fans out contextual actions.
class ExpandableActionItem {
  final IconData icon;
  final String label;
  final Color color;
  final VoidCallback onTap;

  const ExpandableActionItem({
    required this.icon,
    required this.label,
    required this.color,
    required this.onTap,
  });
}

class ExpandableActionMenu extends StatelessWidget {
  final bool open;
  final VoidCallback onToggle;
  final List<ExpandableActionItem> items;

  const ExpandableActionMenu({
    super.key,
    required this.open,
    required this.onToggle,
    required this.items,
  });

  @override
  Widget build(BuildContext context) {
    final dur = ResQNetMotion.of(context, ResQNetMotion.normal);
    final primary = Theme.of(context).colorScheme.primary;

    return Stack(
      alignment: Alignment.bottomRight,
      children: [
        if (open)
          Positioned.fill(
            child: GestureDetector(
              onTap: onToggle,
              child: ColoredBox(color: Colors.black.withValues(alpha: 0.24)),
            ),
          ),
        Padding(
          padding: const EdgeInsets.only(right: 16, bottom: 84),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.end,
            children: [
              if (open)
                ...items.map(
                  (item) => Padding(
                    padding: const EdgeInsets.only(bottom: 10),
                    child: TweenAnimationBuilder<double>(
                      tween: Tween(begin: 0.0, end: 1.0),
                      duration: dur,
                      curve: ResQNetMotion.easeOut,
                      builder: (_, v, child) => Opacity(
                        opacity: v,
                        child: Transform.translate(offset: Offset(0, (1.0 - v) * 14), child: child),
                      ),
                      child: GestureDetector(
                        onTap: () {
                          HapticFeedback.lightImpact();
                          onToggle();
                          item.onTap();
                        },
                        child: LiquidGlassSurface(
                          borderRadius: BorderRadius.circular(24),
                          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(
                                item.label,
                                style: const TextStyle(fontSize: 13.5, fontWeight: FontWeight.w600),
                              ),
                              const SizedBox(width: 10),
                              Container(
                                width: 32,
                                height: 32,
                                decoration: BoxDecoration(
                                  color: item.color,
                                  shape: BoxShape.circle,
                                ),
                                child: Icon(item.icon, color: Colors.white, size: 17),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              Material(
                color: open ? ResQNetColors.darkSurface : primary,
                elevation: 4,
                shadowColor: Colors.black.withValues(alpha: 0.25),
                shape: const CircleBorder(),
                child: InkWell(
                  customBorder: const CircleBorder(),
                  onTap: () {
                    HapticFeedback.selectionClick();
                    onToggle();
                  },
                  child: SizedBox(
                    width: 52,
                    height: 52,
                    child: AnimatedRotation(
                      turns: open ? 0.125 : 0.0,
                      duration: dur,
                      curve: ResQNetMotion.springSoft,
                      child: const Icon(Icons.add_rounded, color: Colors.white, size: 26),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

/// 6. Bottom Search — thumb-friendly liquid-glass search pill positioned cleanly
/// near the bottom of lists (Nearby, Messages).
class BottomSearchPill extends StatelessWidget {
  final TextEditingController controller;
  final String hintText;
  final ValueChanged<String> onChanged;
  final VoidCallback? onClear;

  const BottomSearchPill({
    super.key,
    required this.controller,
    required this.hintText,
    required this.onChanged,
    this.onClear,
  });

  @override
  Widget build(BuildContext context) {
    final hasText = controller.text.isNotEmpty;
    return LiquidGlassSurface(
      borderRadius: BorderRadius.circular(24),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 2),
      child: Row(
        children: [
          Icon(Icons.search_rounded, size: 20, color: Theme.of(context).colorScheme.primary),
          const SizedBox(width: 8),
          Expanded(
            child: TextField(
              controller: controller,
              onChanged: onChanged,
              decoration: InputDecoration(
                filled: false,
                border: InputBorder.none,
                enabledBorder: InputBorder.none,
                focusedBorder: InputBorder.none,
                hintText: hintText,
                isDense: true,
                contentPadding: const EdgeInsets.symmetric(vertical: 10),
              ),
            ),
          ),
          if (hasText)
            IconButton(
              visualDensity: VisualDensity.compact,
              icon: const Icon(Icons.close_rounded, size: 18),
              onPressed: () {
                controller.clear();
                onChanged('');
                onClear?.call();
              },
            ),
        ],
      ),
    );
  }
}

/// 7. Push-over Drawer — layered side navigation that slides and subtly scales
/// the main viewport rightwards with rounded corners.
class PushOverDrawerHost extends StatelessWidget {
  final bool isOpen;
  final VoidCallback onClose;
  final Widget drawer;
  final Widget child;

  const PushOverDrawerHost({
    super.key,
    required this.isOpen,
    required this.onClose,
    required this.drawer,
    required this.child,
  });

  @override
  Widget build(BuildContext context) {
    final dur = ResQNetMotion.of(context, ResQNetMotion.smooth);
    final width = MediaQuery.sizeOf(context).width;
    final drawerWidth = (width * 0.76).clamp(248.0, 320.0);
    final dark = Theme.of(context).brightness == Brightness.dark;

    return ColoredBox(
      color: dark ? const Color(0xFF06090F) : const Color(0xFFEAEEF5),
      child: Stack(
        children: [
          SizedBox(
            width: drawerWidth,
            child: IgnorePointer(
              ignoring: !isOpen,
              child: ExcludeSemantics(
                excluding: !isOpen,
                child: Material(type: MaterialType.transparency, child: drawer),
              ),
            ),
          ),
          AnimatedContainer(
            duration: dur,
            curve: ResQNetMotion.easeOut,
            transform: isOpen
                ? (Matrix4.identity()
                  ..translateByDouble(drawerWidth, 0.0, 0.0, 1.0)
                  ..scaleByDouble(0.88, 0.88, 1.0, 1.0))
                : Matrix4.identity(),
            transformAlignment: Alignment.centerLeft,
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(isOpen ? 28 : 0),
              boxShadow: isOpen
                  ? [
                      BoxShadow(
                        color: Colors.black.withValues(alpha: dark ? 0.55 : 0.16),
                        blurRadius: 30,
                        offset: const Offset(-6, 8),
                      ),
                    ]
                  : const [],
            ),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(isOpen ? 28 : 0),
              child: Stack(
                children: [
                  child,
                  if (isOpen)
                    Positioned.fill(
                      child: GestureDetector(
                        behavior: HitTestBehavior.opaque,
                        onTap: onClose,
                        onHorizontalDragEnd: (d) {
                          if ((d.primaryVelocity ?? 0) < -120) onClose();
                        },
                        child: ColoredBox(color: Colors.black.withValues(alpha: 0.06)),
                      ),
                    ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// 8. Long-press Shortcuts — subtle haptic long-press opens a clean contextual menu.
class LongPressShortcutAction {
  final IconData icon;
  final String label;
  final Color? color;
  final VoidCallback onTap;

  const LongPressShortcutAction({
    required this.icon,
    required this.label,
    this.color,
    required this.onTap,
  });
}

class LongPressActionMenu extends StatelessWidget {
  final String title;
  final List<LongPressShortcutAction> actions;
  final Widget child;

  const LongPressActionMenu({
    super.key,
    required this.title,
    required this.actions,
    required this.child,
  });

  void _showMenu(BuildContext context) {
    HapticFeedback.mediumImpact();
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              title,
              style: Theme.of(ctx).textTheme.titleMedium,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
            const SizedBox(height: 10),
            ...actions.map(
              (a) => ListTile(
                contentPadding: EdgeInsets.zero,
                leading: Icon(a.icon, color: a.color ?? Theme.of(ctx).colorScheme.primary),
                title: Text(a.label, style: TextStyle(color: a.color, fontWeight: FontWeight.w500)),
                onTap: () {
                  Navigator.pop(ctx);
                  a.onTap();
                },
              ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onLongPress: () => _showMenu(context),
      child: child,
    );
  }
}
