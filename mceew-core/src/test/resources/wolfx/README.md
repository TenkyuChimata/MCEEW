The seven feed files are verbatim query responses from a single Wolfx `all_eew` connection
on 2026-12-09. The list digests cover the original 50 rows. The public API documentation
does not list CWA, whose historical shape is covered by the current-schema fixtures.

The six named JMA examples are historical HTTP payloads from the examples linked by
[Wolfx Open API](https://wolfx.jp/docs/open-api), under
`https://wolfx.jp/examples/jma_eew/<name>.json`. Tests add the WebSocket `type`
when replaying these examples. Variations for sequencing, corrections and malformed
fields are constructed in memory.
