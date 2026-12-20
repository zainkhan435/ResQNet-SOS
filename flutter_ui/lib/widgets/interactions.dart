import 'dart:async';
import 'dart:math' as math;
import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../theme/resqnet_theme.dart';

/// 11. Liquid Glass — restrained translucent surface with subtle blur,
/// delicate tint, and hairline specular border. Reserve for floating controls.
class LiquidGlassSurface extends StatelessWidget {
  final Widget child;
  final BorderRadius borderRadius;
  final EdgeInsetsGeometry? padding;
  final double blurSigma;
  final Color? tintColor;
  final bool showBorder;

  const LiquidGlassSurface({
    super.key,
    required this.child,
    this.borderRadius = const BorderRadius.all(Radius.circular(28)),
    this.padding,
    this.blurSigma = 14,
    this.tintColor,
    this.showBorder = true,
  });

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    final reduced = ResQNetMotion.isReduced(context);
    final baseTint = tintColor ??
        (dark
            ? ResQNetColors.darkSurface.withValues(alpha: 0.78)
            : ResQNetColors.lightSurface.withValues(alpha: 0.82));
    final borderColor = dark
        ? Colors.white.withValues(alpha: 0.14)
        : Colors.white.withValues(alpha: 0.85);
    final outerShadow = dark
        ? Colors.black.withValues(alpha: 0.36)
        : const Color(0xFF0F172A).withValues(alpha: 0.08);

    final inner = Container(
      padding: padding,
      decoration: BoxDecoration(
        color: baseTint,
        borderRadius: borderRadius,
        border: showBorder ? Border.all(color: borderColor, width: 0.9) : null,
      ),
      child: child,
    );

    return Container(
      decoration: BoxDecoration(
        borderRadius: borderRadius,
        boxShadow: [
          BoxShadow(
            color: outerShadow,
            blurRadius: 18,
            offset: const Offset(0, 6),
          ),
        ],
      ),
      child: ClipRRect(
        borderRadius: borderRadius,
        child: reduced
            ? inner
            : BackdropFilter(
                filter: ImageFilter.blur(sigmaX: blurSigma, sigmaY: blurSigma),
                child: inner,
              ),
      ),
    );
  }
}

/// 1. Spinner to Check — transitions idle -> spinner -> verified check ONLY
/// when [onPressed] returns true. If false, triggers a gentle horizontal shake.
enum _SpinnerState { idle, loading, success }

class SpinnerToCheckButton extends StatefulWidget {
  final String label;
  final String successLabel;
  final IconData? icon;
  final Future<bool> Function()? onPressed;
  final Color? backgroundColor;
  final Color? foregroundColor;
  final bool tonal;
  final bool compact;
  final String? disabledReason;

  const SpinnerToCheckButton({
    super.key,
    required this.label,
    this.successLabel = 'Done',
    this.icon,
    required this.onPressed,
    this.backgroundColor,
    this.foregroundColor,
    this.tonal = false,
    this.compact = false,
    this.disabledReason,
  });

  @override
  State<SpinnerToCheckButton> createState() => _SpinnerToCheckButtonState();
}

class _SpinnerToCheckButtonState extends State<SpinnerToCheckButton> {
  _SpinnerState _state = _SpinnerState.idle;
  int _errorTick = 0;
  Timer? _resetTimer;

  @override
  void dispose() {
    _resetTimer?.cancel();
    super.dispose();
  }

  Future<void> _handleTap() async {
    if (widget.onPressed == null || _state == _SpinnerState.loading) return;
    HapticFeedback.lightImpact();
    setState(() => _state = _SpinnerState.loading);
    bool ok = false;
    try {
      ok = await widget.onPressed!();
    } catch (_) {
      ok = false;
    }
    if (!mounted) return;
    if (ok) {
      HapticFeedback.mediumImpact();
      setState(() => _state = _SpinnerState.success);
      _resetTimer?.cancel();
      _resetTimer = Timer(const Duration(milliseconds: 1800), () {
        if (mounted) setState(() => _state = _SpinnerState.idle);
      });
    } else {
      HapticFeedback.vibrate();
      setState(() {
        _state = _SpinnerState.idle;
        _errorTick++;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final bg = _state == _SpinnerState.success
        ? ResQNetColors.safeGreen
        : (widget.backgroundColor ??
            (widget.tonal ? Theme.of(context).colorScheme.surfaceContainerHighest : Theme.of(context).colorScheme.primary));
    final fg = _state == _SpinnerState.success
        ? Colors.white
        : (widget.foregroundColor ??
            (widget.tonal ? Theme.of(context).colorScheme.primary : Colors.white));

    final child = AnimatedSwitcher(
      duration: ResQNetMotion.of(context, ResQNetMotion.normal),
      transitionBuilder: (w, anim) => ScaleTransition(
        scale: Tween<double>(begin: 0.85, end: 1.0).animate(anim),
        child: FadeTransition(opacity: anim, child: w),
      ),
      child: switch (_state) {
        _SpinnerState.loading => SizedBox(
            key: const ValueKey('loading'),
            width: 18,
            height: 18,
            child: CircularProgressIndicator(strokeWidth: 2.2, color: fg),
          ),
        _SpinnerState.success => Row(
            key: const ValueKey('success'),
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.check_rounded, size: 18),
              const SizedBox(width: 6),
              Text(widget.successLabel),
            ],
          ),
        _SpinnerState.idle => Row(
            key: const ValueKey('idle'),
            mainAxisSize: MainAxisSize.min,
            children: [
              if (widget.icon != null) ...[
                Icon(widget.icon, size: 18),
                const SizedBox(width: 6),
              ],
              Flexible(
                child: Text(
                  widget.label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
              ),
            ],
          ),
      },
    );

    final button = ShakeOnError(
      errorCount: _errorTick,
      child: AnimatedContainer(
        duration: ResQNetMotion.of(context, ResQNetMotion.normal),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(ResQNetRadius.md),
        ),
        child: Material(
          color: widget.onPressed == null ? bg.withValues(alpha: 0.42) : bg,
          borderRadius: BorderRadius.circular(ResQNetRadius.md),
          child: InkWell(
            borderRadius: BorderRadius.circular(ResQNetRadius.md),
            onTap: widget.onPressed == null ? null : _handleTap,
            child: Padding(
              padding: widget.compact
                  ? const EdgeInsets.symmetric(horizontal: 12, vertical: 9)
                  : const EdgeInsets.symmetric(horizontal: 16, vertical: 13),
              child: DefaultTextStyle.merge(
                style: TextStyle(color: fg, fontWeight: FontWeight.w600, fontSize: widget.compact ? 13 : 14),
                child: IconTheme.merge(
                  data: IconThemeData(color: fg),
                  child: Center(child: child),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    if (widget.onPressed == null && widget.disabledReason != null) {
      return ExplainDisabledWrapper(
        enabled: false,
        reason: widget.disabledReason!,
        child: button,
      );
    }
    return button;
  }
}

/// 2. Hold to Fill — holding fills a smooth progress bar and triggers [onConfirmed]
/// with haptic ticks. Never blocks accessibility (supports standard semantics tap).
class HoldToFillButton extends StatefulWidget {
  final String label;
  final String holdHint;
  final IconData icon;
  final Color color;
  final Color? backgroundColor;
  final Duration holdDuration;
  final VoidCallback onConfirmed;

  const HoldToFillButton({
    super.key,
    required this.label,
    this.holdHint = 'Hold to send',
    required this.icon,
    required this.color,
    this.backgroundColor,
    this.holdDuration = const Duration(milliseconds: 900),
    required this.onConfirmed,
  });

  @override
  State<HoldToFillButton> createState() => _HoldToFillButtonState();
}

class _HoldToFillButtonState extends State<HoldToFillButton> with SingleTickerProviderStateMixin {
  late final AnimationController _ctrl;
  Timer? _resetTimer;
  bool _completed = false;

  @override
  void initState() {
    super.initState();
    _ctrl = AnimationController(vsync: this, duration: widget.holdDuration)
      ..addStatusListener((status) {
        if (status == AnimationStatus.completed && !_completed) {
          _completed = true;
          HapticFeedback.heavyImpact();
          widget.onConfirmed();
          _resetTimer?.cancel();
          _resetTimer = Timer(const Duration(milliseconds: 700), () {
            if (!mounted) return;
            setState(() => _completed = false);
            _ctrl.reset();
          });
        }
      });
  }

  @override
  void dispose() {
    _resetTimer?.cancel();
    _ctrl.dispose();
    super.dispose();
  }

  void _startHold() {
    if (_completed) return;
    HapticFeedback.selectionClick();
    _ctrl.forward();
  }

  void _cancelHold() {
    if (_completed) return;
    if (_ctrl.status == AnimationStatus.forward) {
      _ctrl.reverse();
    }
  }

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    final bg = widget.backgroundColor ??
        (dark ? widget.color.withValues(alpha: 0.16) : widget.color.withValues(alpha: 0.1));

    return Semantics(
      button: true,
      label: widget.label,
      onTap: widget.onConfirmed,
      child: GestureDetector(
        onLongPressStart: (_) => _startHold(),
        onLongPressEnd: (_) => _cancelHold(),
        onTapDown: (_) => _startHold(),
        onTapUp: (_) => _cancelHold(),
        onTapCancel: _cancelHold,
        child: ClipRRect(
          borderRadius: BorderRadius.circular(ResQNetRadius.md),
          child: Container(
            height: 46,
            decoration: BoxDecoration(
              color: bg,
              borderRadius: BorderRadius.circular(ResQNetRadius.md),
              border: Border.all(color: widget.color.withValues(alpha: 0.35)),
            ),
            child: Stack(
              children: [
                AnimatedBuilder(
                  animation: _ctrl,
                  builder: (_, _) => FractionallySizedBox(
                    widthFactor: _ctrl.value.clamp(0.0, 1.0),
                    heightFactor: 1.0,
                    child: Container(color: widget.color.withValues(alpha: 0.28)),
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      Icon(
                        _completed ? Icons.check_circle_rounded : widget.icon,
                        size: 18,
                        color: widget.color,
                      ),
                      const SizedBox(width: 8),
                      Flexible(
                        child: Text(
                          _completed ? 'Confirmed' : widget.label,
                          style: TextStyle(
                            fontSize: 13.5,
                            fontWeight: FontWeight.w700,
                            color: widget.color,
                          ),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ),
                      if (!_completed) ...[
                        const SizedBox(width: 6),
                        Text(
                          '(${widget.holdHint})',
                          style: TextStyle(
                            fontSize: 11,
                            color: widget.color.withValues(alpha: 0.8),
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// 3. Slide to Confirm — deliberate thumb-slide bar with smooth spring-back.
class SlideToConfirmBar extends StatefulWidget {
  final String label;
  final String confirmedLabel;
  final Color accentColor;
  final IconData icon;
  final VoidCallback onConfirmed;

  const SlideToConfirmBar({
    super.key,
    required this.label,
    this.confirmedLabel = 'Confirmed',
    required this.accentColor,
    this.icon = Icons.arrow_forward_rounded,
    required this.onConfirmed,
  });

  @override
  State<SlideToConfirmBar> createState() => _SlideToConfirmBarState();
}

class _SlideToConfirmBarState extends State<SlideToConfirmBar> with SingleTickerProviderStateMixin {
  double _dragFraction = 0.0;
  bool _confirmed = false;
  late final AnimationController _snapCtrl;
  double _snapFrom = 0.0;

  @override
  void initState() {
    super.initState();
    _snapCtrl = AnimationController(vsync: this, duration: const Duration(milliseconds: 240))
      ..addListener(() {
        setState(() {
          _dragFraction = _snapFrom * (1.0 - Curves.easeOutCubic.transform(_snapCtrl.value));
        });
      });
  }

  @override
  void dispose() {
    _snapCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    const height = 54.0;
    const thumbSize = 46.0;
    const pad = 4.0;

    return LayoutBuilder(
      builder: (ctx, constraints) {
        final maxTravel = math.max(1.0, constraints.maxWidth - thumbSize - (pad * 2));
        return Semantics(
          button: true,
          label: widget.label,
          onTap: () {
            if (_confirmed) return;
            setState(() {
              _confirmed = true;
              _dragFraction = 1.0;
            });
            widget.onConfirmed();
          },
          child: Container(
            height: height,
            decoration: BoxDecoration(
              color: _confirmed
                  ? ResQNetColors.safeGreen.withValues(alpha: dark ? 0.24 : 0.14)
                  : widget.accentColor.withValues(alpha: dark ? 0.2 : 0.12),
              borderRadius: BorderRadius.circular(ResQNetRadius.pill),
              border: Border.all(
                color: (_confirmed ? ResQNetColors.safeGreen : widget.accentColor).withValues(alpha: 0.35),
              ),
            ),
            child: Stack(
              alignment: Alignment.center,
              children: [
                AnimatedOpacity(
                  duration: ResQNetMotion.of(context, ResQNetMotion.quick),
                  opacity: _confirmed ? 1.0 : (1.0 - _dragFraction * 1.15).clamp(0.0, 1.0),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 54),
                    child: Text(
                      _confirmed ? widget.confirmedLabel : widget.label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        fontWeight: FontWeight.w700,
                        fontSize: 14,
                        color: _confirmed ? ResQNetColors.safeGreen : widget.accentColor,
                      ),
                    ),
                  ),
                ),
                Positioned(
                  left: pad + (_dragFraction * maxTravel),
                  top: pad,
                  child: GestureDetector(
                    onHorizontalDragUpdate: (d) {
                      if (_confirmed) return;
                      final next = (_dragFraction + d.delta.dx / maxTravel).clamp(0.0, 1.0);
                      setState(() => _dragFraction = next);
                    },
                    onHorizontalDragEnd: (_) {
                      if (_confirmed) return;
                      if (_dragFraction >= 0.84) {
                        HapticFeedback.heavyImpact();
                        setState(() {
                          _confirmed = true;
                          _dragFraction = 1.0;
                        });
                        widget.onConfirmed();
                      } else {
                        _snapFrom = _dragFraction;
                        _snapCtrl.forward(from: 0);
                      }
                    },
                    child: Container(
                      width: thumbSize,
                      height: thumbSize,
                      decoration: BoxDecoration(
                        color: _confirmed ? ResQNetColors.safeGreen : widget.accentColor,
                        shape: BoxShape.circle,
                        boxShadow: [
                          BoxShadow(
                            color: (_confirmed ? ResQNetColors.safeGreen : widget.accentColor).withValues(alpha: 0.35),
                            blurRadius: 8,
                            offset: const Offset(0, 2),
                          ),
                        ],
                      ),
                      child: Icon(
                        _confirmed ? Icons.check_rounded : widget.icon,
                        color: Colors.white,
                        size: 22,
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

/// 4. Shake on Error — gentle horizontal damped shake whenever [errorCount] increments.
class ShakeOnError extends StatefulWidget {
  final int errorCount;
  final Widget child;

  const ShakeOnError({super.key, required this.errorCount, required this.child});

  @override
  State<ShakeOnError> createState() => _ShakeOnErrorState();
}

class _ShakeOnErrorState extends State<ShakeOnError> with SingleTickerProviderStateMixin {
  late final AnimationController _ctrl;

  @override
  void initState() {
    super.initState();
    _ctrl = AnimationController(vsync: this, duration: const Duration(milliseconds: 340));
  }

  @override
  void didUpdateWidget(covariant ShakeOnError oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.errorCount != oldWidget.errorCount && widget.errorCount > 0) {
      if (!ResQNetMotion.isReduced(context)) {
        HapticFeedback.lightImpact();
        _ctrl.forward(from: 0);
      }
    }
  }

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: _ctrl,
      builder: (_, child) {
        final t = _ctrl.value;
        final dx = math.sin(t * math.pi * 4) * (1.0 - t) * 7.0;
        return Transform.translate(offset: Offset(dx, 0), child: child);
      },
      child: widget.child,
    );
  }
}

/// 5. Heart Pop — refined spring pop and subtle halo on favorite / safety confirmation.
class HeartPopButton extends StatefulWidget {
  final bool active;
  final VoidCallback onTap;
  final String? tooltip;
  final Color activeColor;

  const HeartPopButton({
    super.key,
    required this.active,
    required this.onTap,
    this.tooltip,
    this.activeColor = ResQNetColors.safeGreen,
  });

  @override
  State<HeartPopButton> createState() => _HeartPopButtonState();
}

class _HeartPopButtonState extends State<HeartPopButton> with SingleTickerProviderStateMixin {
  late final AnimationController _ctrl;

  @override
  void initState() {
    super.initState();
    _ctrl = AnimationController(vsync: this, duration: const Duration(milliseconds: 380));
  }

  @override
  void didUpdateWidget(covariant HeartPopButton oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!oldWidget.active && widget.active && !ResQNetMotion.isReduced(context)) {
      _ctrl.forward(from: 0);
    }
  }

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return IconButton(
      tooltip: widget.tooltip ?? 'Mark safe / favorite',
      onPressed: () {
        HapticFeedback.lightImpact();
        if (!ResQNetMotion.isReduced(context)) {
          _ctrl.forward(from: 0);
        }
        widget.onTap();
      },
      icon: AnimatedBuilder(
        animation: _ctrl,
        builder: (_, _) {
          final t = _ctrl.value;
          final scale = t == 0
              ? 1.0
              : 1.0 + math.sin(t * math.pi) * 0.32;
          return Stack(
            alignment: Alignment.center,
            children: [
              if (t > 0 && t < 1)
                Opacity(
                  opacity: (1.0 - t) * 0.45,
                  child: Transform.scale(
                    scale: 0.9 + (t * 0.8),
                    child: Container(
                      width: 22,
                      height: 22,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        border: Border.all(color: widget.activeColor, width: 2),
                      ),
                    ),
                  ),
                ),
              Transform.scale(
                scale: scale,
                child: Icon(
                  widget.active ? Icons.favorite_rounded : Icons.favorite_border_rounded,
                  color: widget.active ? widget.activeColor : Theme.of(context).iconTheme.color,
                  size: 21,
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}

/// 6. Expand to Screen — smooth modal screen expansion transition with rounded clip.
Future<T?> pushExpandedScreen<T>(
  BuildContext context, {
  required WidgetBuilder builder,
}) {
  final reduced = ResQNetMotion.isReduced(context);
  return Navigator.of(context).push<T>(
    PageRouteBuilder<T>(
      opaque: false,
      barrierDismissible: true,
      barrierColor: Colors.black.withValues(alpha: 0.32),
      transitionDuration: reduced ? Duration.zero : const Duration(milliseconds: 300),
      reverseTransitionDuration: reduced ? Duration.zero : const Duration(milliseconds: 220),
      pageBuilder: (ctx, _, _) => builder(ctx),
      transitionsBuilder: (_, anim, _, child) {
        if (reduced) return child;
        final curved = CurvedAnimation(parent: anim, curve: Curves.easeOutCubic);
        return FadeTransition(
          opacity: curved,
          child: ScaleTransition(
            scale: Tween<double>(begin: 0.93, end: 1.0).animate(curved),
            child: SlideTransition(
              position: Tween<Offset>(begin: const Offset(0, 0.05), end: Offset.zero).animate(curved),
              child: child,
            ),
          ),
        );
      },
    ),
  );
}

/// 7. Copied Feedback — copies [value] and switches to check + "Copied" state for 2s.
class CopyFeedbackButton extends StatefulWidget {
  final String value;
  final String label;
  final bool iconOnly;
  final String? snackbarMessage;

  const CopyFeedbackButton({
    super.key,
    required this.value,
    this.label = 'Copy',
    this.iconOnly = false,
    this.snackbarMessage,
  });

  @override
  State<CopyFeedbackButton> createState() => _CopyFeedbackButtonState();
}

class _CopyFeedbackButtonState extends State<CopyFeedbackButton> {
  bool _copied = false;
  Timer? _timer;

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  void _copy() {
    Clipboard.setData(ClipboardData(text: widget.value));
    HapticFeedback.lightImpact();
    setState(() => _copied = true);
    if (widget.snackbarMessage != null && mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(widget.snackbarMessage!), duration: const Duration(milliseconds: 1400)),
      );
    }
    _timer?.cancel();
    _timer = Timer(const Duration(seconds: 2), () {
      if (mounted) setState(() => _copied = false);
    });
  }

  @override
  Widget build(BuildContext context) {
    final color = _copied ? ResQNetColors.safeGreen : Theme.of(context).colorScheme.primary;
    if (widget.iconOnly) {
      return IconButton(
        tooltip: _copied ? 'Copied' : widget.label,
        onPressed: _copy,
        icon: AnimatedSwitcher(
          duration: ResQNetMotion.of(context, ResQNetMotion.quick),
          child: Icon(
            _copied ? Icons.check_rounded : Icons.copy_rounded,
            key: ValueKey(_copied),
            color: color,
            size: 18,
          ),
        ),
      );
    }
    return TextButton.icon(
      onPressed: _copy,
      icon: Icon(_copied ? Icons.check_rounded : Icons.copy_rounded, size: 16, color: color),
      label: Text(
        _copied ? 'Copied' : widget.label,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: TextStyle(color: color),
      ),
    );
  }
}

/// 8. Explain Disabled State — tapping a disabled control explains WHY it is unavailable.
class ExplainDisabledWrapper extends StatelessWidget {
  final bool enabled;
  final String reason;
  final Widget child;

  const ExplainDisabledWrapper({
    super.key,
    required this.enabled,
    required this.reason,
    required this.child,
  });

  @override
  Widget build(BuildContext context) {
    if (enabled) return child;
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: () {
        HapticFeedback.selectionClick();
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(reason), duration: const Duration(milliseconds: 2200)),
        );
      },
      child: AbsorbPointer(child: Opacity(opacity: 0.56, child: child)),
    );
  }
}

/// 9. Expandable Plus Menu — rotates a '+' button smoothly into '×' and reveals
/// contextual creation/attachment options in a liquid-glass strip.
class PlusMenuItem {
  final IconData icon;
  final String label;
  final Color? color;
  final VoidCallback onTap;

  const PlusMenuItem({
    required this.icon,
    required this.label,
    this.color,
    required this.onTap,
  });
}

class ExpandablePlusMenu extends StatefulWidget {
  final List<PlusMenuItem> items;
  final Color? accentColor;

  const ExpandablePlusMenu({super.key, required this.items, this.accentColor});

  @override
  State<ExpandablePlusMenu> createState() => _ExpandablePlusMenuState();
}

class _ExpandablePlusMenuState extends State<ExpandablePlusMenu> {
  final LayerLink _link = LayerLink();
  OverlayEntry? _entry;
  bool _open = false;

  @override
  void dispose() {
    _removeOverlay();
    super.dispose();
  }

  void _removeOverlay() {
    _entry?.remove();
    _entry = null;
  }

  void _toggle() {
    HapticFeedback.selectionClick();
    if (_open) {
      _removeOverlay();
      setState(() => _open = false);
      return;
    }
    setState(() => _open = true);
    _entry = OverlayEntry(
      builder: (ctx) => Stack(
        children: [
          Positioned.fill(
            child: GestureDetector(
              behavior: HitTestBehavior.translucent,
              onTap: _toggle,
              child: const SizedBox.expand(),
            ),
          ),
          CompositedTransformFollower(
            link: _link,
            showWhenUnlinked: false,
            targetAnchor: Alignment.topLeft,
            followerAnchor: Alignment.bottomLeft,
            offset: const Offset(0, -10),
            child: Material(
              color: Colors.transparent,
              child: LiquidGlassSurface(
                borderRadius: BorderRadius.circular(20),
                padding: const EdgeInsets.symmetric(vertical: 6, horizontal: 6),
                child: IntrinsicWidth(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: widget.items
                        .map(
                          (item) => InkWell(
                            borderRadius: BorderRadius.circular(14),
                            onTap: () {
                              _toggle();
                              item.onTap();
                            },
                            child: Padding(
                              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
                              child: Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Icon(item.icon, size: 19, color: item.color ?? Theme.of(ctx).colorScheme.primary),
                                  const SizedBox(width: 10),
                                  Text(
                                    item.label,
                                    style: TextStyle(
                                      fontSize: 13.5,
                                      fontWeight: FontWeight.w600,
                                      color: Theme.of(ctx).colorScheme.onSurface,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        )
                        .toList(),
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
    Overlay.of(context).insert(_entry!);
  }

  @override
  Widget build(BuildContext context) {
    final color = widget.accentColor ?? Theme.of(context).colorScheme.primary;
    return CompositedTransformTarget(
      link: _link,
      child: IconButton(
        tooltip: _open ? 'Close menu' : 'Attachments & actions',
        onPressed: _toggle,
        icon: AnimatedRotation(
          turns: _open ? 0.125 : 0.0,
          duration: ResQNetMotion.of(context, ResQNetMotion.normal),
          curve: ResQNetMotion.springSoft,
          child: Icon(Icons.add_circle_outline_rounded, color: color, size: 26),
        ),
      ),
    );
  }
}

/// 10. Bouncy Switch — tactile spring-like thumb travel with restrained bounce.
class BouncySwitch extends StatelessWidget {
  final bool value;
  final ValueChanged<bool> onChanged;
  final Color? activeColor;

  const BouncySwitch({
    super.key,
    required this.value,
    required this.onChanged,
    this.activeColor,
  });

  @override
  Widget build(BuildContext context) {
    final active = activeColor ?? ResQNetColors.safeGreen;
    final dark = Theme.of(context).brightness == Brightness.dark;
    final trackOff = dark ? ResQNetColors.darkBorder : const Color(0xFFD9DFE9);
    final dur = ResQNetMotion.of(context, const Duration(milliseconds: 260));

    return Semantics(
      toggled: value,
      child: GestureDetector(
        onTap: () {
          HapticFeedback.selectionClick();
          onChanged(!value);
        },
        child: AnimatedContainer(
          duration: dur,
          curve: ResQNetMotion.easeOut,
          width: 48,
          height: 28,
          padding: const EdgeInsets.all(3),
          decoration: BoxDecoration(
            color: value ? active : trackOff,
            borderRadius: BorderRadius.circular(999),
          ),
          child: AnimatedAlign(
            duration: dur,
            curve: ResQNetMotion.isReduced(context) ? Curves.linear : ResQNetMotion.springSoft,
            alignment: value ? Alignment.centerRight : Alignment.centerLeft,
            child: Container(
              width: 22,
              height: 22,
              decoration: BoxDecoration(
                color: Colors.white,
                shape: BoxShape.circle,
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withValues(alpha: 0.16),
                    blurRadius: 4,
                    offset: const Offset(0, 1.5),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
