# Fold Energy source audit checkpoint

Recovery branch, **source only; not a playable or final release**. This slice follows the first rebuilt Fold Energy source checkpoint. Startup defaults and real efficiency are unchanged.

- The audited targets are 1.20.1 vanilla's six exact coal conversion recipes, plus no parallel routes manufacturing coal, ore, coal blocks, substrate or fuel chips. Ingredients, outputs, stack counts and actual serializer keys are checked. The supported observation envelope is Forge + Void Aperture, optionally JEI; unknown loaded/selected datapacks or mods remain fail-closed for fuel.
- The anti-loop reference floor remains 12 units per coal, 108 per coal block, 48 per either coal ore (potential four-coal yield), increased if the configured policy already costs more. An I-tier candidate chip needs two coal blocks, one real 100-unit substrate and 120 further units, inequality `216+100+120>400` (36 units loss per chip). This bound is not an experimental runtime result.
- Runtime callbacks can read the graph and present an accurate lock reason during the explicitly opted-in experiment. **Fuel recipes and automatic generation still do not exist in this slice.** Even success reports `AUDITED_WITHOUT_METERING`. Do not bypass or promote it until all real White/Orbit coal outputs and Forge world compatibility are implemented and verified together.
- Data reload invalidates cached diagnostics. Real machine processing, previously held materials, and manual crank remain independent. No changes to Orbit or worlds. Next consumers should use the explicit shared floor at the real point of coal output, not just in UI. No JEI synthetic fuel entry.

Original behavior report/six recipe values were checked against the historical d90 package and original local 1.20.1 vanilla assets. Code, patch, SHA and test results are from this new reconstruction only.

Recorded source checks: 306 new graph/tariff assertions plus 28,813 balance and 1,209 conditioning assertions; optional JEI Java was unchanged and excluded from offline mapped compile. No Forge process launched.
