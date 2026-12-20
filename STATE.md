# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M8
COMPLETED_MILESTONES: [M1, M2, M3, M4, M5, M6, M7]
LAST_VERIFICATION: PASS (M1-M7)

## Next Action
Implement Milestone M8 in SPEC.md: remove the YouTube AccessibilityService, remove the built-in YouTube WebView tab and Dashboard YouTube card (leaving 4 tabs: Dashboard, Logs, Apps, Lists), pre-bypass common Indian UPI & banking apps by default, and pass `./scripts/verify.sh --final`.

## Lessons Learned
- Indian UPI apps (GPay) hard-block payments whenever a sideloaded app has an AccessibilityService active, even if VPN-bypassed and package-scoped.
- User prefers a lean 4-tab DNS blocker with no YouTube companion modules.
- Keep TUN routing strictly DNS-only (`10.111.222.1/32` and `fd00:111:222::1/128`).
