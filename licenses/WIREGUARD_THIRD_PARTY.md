The embedded userspace WireGuard implementation is sourced at build time from
`seo-rii/morphe-patches`, pinned to commit
`d03b7439f517eeed13d12edc1f922ee0e640cd13`.

The manual GitHub Actions workflow copies that revision's `LICENSE`, `NOTICE`
and `native/wireguard/licenses/` into `app/src/main/assets/wireguard/licenses/`
so the built APK carries the upstream notices. No native binary is redistributed
in this patch bundle.
