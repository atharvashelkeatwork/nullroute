# STATE.md

STATUS: IN_PROGRESS
CURRENT_MILESTONE: M1
COMPLETED_MILESTONES: []
LAST_VERIFICATION: NOT_RUN

## Next Action
Initialize the Gradle Android project scaffold (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`) and implement Milestone M1 (`DomainFilterEngine`, bundled assets, and JVM unit tests).

## Lessons Learned
- Keep TUN routing strictly DNS-only (`10.111.222.1/32` and `fd00:111:222::1/128`); never route `0.0.0.0/0`.
- Keep `YouTubeAdSkipAccessibilityService` strictly scoped to `com.google.android.youtube` in XML config.
