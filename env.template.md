# Configuration guide | no values supplied

Proposed names for future adapters. This Markdown is documentation only. Never load it as an environment file. Start offline with synthetic fixtures. Missing protected configuration must fail closed for the affected integration and leave guest practice available.

|Name and meaning|Owner and location|Required phase and class|Setup, absence and logging|
|---|---|---|---|
|ANDROID_HOME — SDK directory|Developer, local OS environment|M00.02 build, private path|Point to verified SDK through local setup. Missing blocks build unless approved IDE path exists. Log presence only.|
|JAVA_HOME — selected JDK|Developer, local OS environment|M00.02 build, private path|Select reviewed toolchain. If absent verify configured build JDK or stop. Redact home path.|
|STUDY_MODE — adapter selection|Build owner, variant configuration|M02.02 fixture build, internal|Use isolated fixture mode. Unknown disables transport. Release must reject fake trust. Log mode only.|
|PACK_BASE_URL — source of manifests|Release owner, reviewed build configuration|M06.02 real distribution only, public endpoint|Allowlisted HTTPS origin only. Missing uses installed packs or synthetic source in tests. Omit query and full URL from logs.|
|PACK_PUBLIC_KEY — verification material|Release owner, pinned app resource|M06.01 verification, public integrity-sensitive|Verify fingerprint independently. Missing rejects downloads. Tests use separate ephemeral pair. Log approved key label only.|
|PACK_SIGNING_KEY_REF — points to signing service|Release custodian, server secret manager|M07.04 real publication only, restricted|Bind through protected signing role. Missing blocks signing. Simulate locally. Never log reference or key.|
|STUDIO_ISSUER — trusted staff issuer|Identity owner, Worker config|M07.01 real staff access, internal|Set reviewed issuer with paired audience. Missing denies access. Fake issuer in tests. Log validation category only.|
|STUDIO_AUDIENCE — intended service|Identity owner, Worker config|M07.01 real staff access, internal|Bind expected audience explicitly. No wildcard. Missing rejects token. Redact claims.|
|CONTENT_DB — editorial metadata binding|Cloud owner, Worker binding|M07.02 optional service, restricted|Bind isolated D1 per stage. Missing blocks writes. Use in-memory fixture. Never log binding identifiers or rows.|
|PACK_BUCKET — object binding|Cloud owner, Worker binding|M07.04 optional publication, restricted|Bind stage-specific R2 with minimal rights. Missing disables publication. Fake object store locally. Hide object paths.|
|REPORT_ENDPOINT — correction receiver|Service owner, reviewed client config|M08.01 real submission only, internal|Verify allowed origin. Missing leaves report unsent with cancellation. Fake receipt in tests. Never log payload.|
|LEARNER_CLIENT_ID — public identity app reference|Identity owner, app variant|M10.01 optional sign-in, public identifier|Register exact callback per stage. Missing disables sign-in. Fake callback tests only. Redact identifiers.|
|RELEASE_KEY_ALIAS — protected signing selector|Release custodian, secure CI configuration|After M12.02 only, restricted|Use authorized signing job. Missing blocks release. Debug credentials remain isolated. Never log selector or passwords.|

## Setup and rotation
Inventory names and owners first. Confirm the intended stage and authorization per constraint.md. Supply local paths outside version control. Materialize public configuration only after review. Bind secrets server-side through the responsible owner. Never put private material in resources, BuildConfig, shell history or prompts.

Test each missing variable with a fake adapter and record the visible result in Checklist.md. Verify release output excludes fixture keys and developer paths. For rotation overlap approved verification keys during migration, retire the old signer after client coverage review and rehearse revocation. Keep production entirely disconnected in this phase.