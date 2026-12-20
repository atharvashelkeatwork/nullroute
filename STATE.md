# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M7
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6]
LAST_VERIFICATION: PASS (M1-M6)

## Next Action
Implement Milestone M7 in SPEC.md: upgrade blocklist parser & auto-sync high-coverage lists (HaGeZi PRO + OISD Big), handle HTTPS(65)/SVCB(64) blocked DNS responses, fix YouTube WebView fullscreen/rotation/state retention (`configChanges` + immersive overlay + BackHandler), and polish the Material 3 UI/UX across all tabs.

## Lessons Learned
- `canyoublockit.com` eXtreme test leaked ~50% because bundled blocklist was small and HTTPS(65)/SVCB(64) + plain-domain lists need full support.
- `MainActivity` lacked `android:configChanges`, causing rotation in YouTube fullscreen to reset the WebView.
- Keep TUN routing strictly DNS-only (`10.111.222.1/32` and `fd00:111:222::1/128`) and Accessibility strictly scoped to `com.google.android.youtube`.
