The seven feed files are verbatim query responses from a single Wolfx `all_eew` connection
on 2026-12-09. The list digests cover the original 50 rows.
[cwa_eew.json](cwa_eew.json) is the unmodified CWA HTTP response retrieved on
2026-12-09. It includes a numeric `ID` and `isCancel: false`. Tests supply the
WebSocket discriminator and construct cancellation variants in memory.

The six named JMA examples are historical HTTP payloads from the examples linked by
[Wolfx Open API](https://wolfx.jp/docs/open-api), under
`https://wolfx.jp/examples/jma_eew/<name>.json`. Tests add the WebSocket `type`
when replaying these examples. Variations for sequencing, corrections and malformed
fields are constructed in memory.

The eight named [tsunami fixtures](jma_tsunami/) are unmodified historical
responses linked from [Wolfx's tsunami API guide](https://wolfx.jp/docs/open-api)
under `https://wolfx.jp/examples/jma_tsunami/<name>.json`. The two live HTTP
captures were retrieved on 2026-12-09 from
[jma_tsunami.json](https://api.wolfx.jp/jma_tsunami.json)
([saved snapshot](jma_tsunami/live.json)) and
[jma_special_eq.json](https://api.wolfx.jp/jma_special_eq.json)
([saved snapshot](jma_special_eq.json)). Tests supply the WebSocket discriminator
and use controlled clocks or explicit lease and report revisions for replay.
The special earthquake capture contains the VYSE52 regular explanation.
[jma_special_eq_backfill.json](jma_special_eq_backfill.json) adapts three archived
headlines and issue times to Wolfx's product schema with synthetic IDs. These
come from the [JMA Nankai publication history](https://ds.data.jma.go.jp/svd/eew/data/nteq/index.html)
and the [Hokkaido–Sanriku publication of 9 December 2025](https://www.jma.go.jp/jma/press/2512/09b/nceq202512090200.html).
Correction, withdrawal and ordering scenarios are constructed in memory.
