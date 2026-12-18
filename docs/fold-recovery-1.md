# Fold energy source recovery 1 | internal development checkpoint

**Not a JAR or release. Do not run this experiment on an existing world.** Restored code has a different Git lineage from the lost original. This slice starts at the verified batch 1 source ZIP; it does not include the later compact/wider production branches.

* Verified source ZIP SHA-256: `8f6a2281110a3ea585f631c460b76b68dfb556e118cab68ecb3f366ea478bff6`.
* Verified historical binary consulted for behavior/assets: `d90f0e10eb4e02ba9d4e6cfca91a1cd6fae07e10b59f926dd7e41e7f96996d6e`. Selected assets/recipes were recovered byte-for-byte; the Java implementation was rewritten, not restored as original source or original Git.
* Recovered version marker: `0.2.0-recovery.fold.1`. Conservative pilot overrides `-Dva.foldEnergy=true -Dva.experimentalProcess=true`; normal worlds default to off **for this slice only**.

## Implemented

- Real owner-operated hand-crank pedestal (100 per action; 20-tick cooldown; 800 cap); transferable 800-capacity cells; 6,400-capacity bank and 51,200-capacity tower. All stable placements, charge/discharge, balance reads, and payment occur on the server. Only physically adjacent same-owner loaded banks are selected. Energy is reserved, charged only on an accepted step, and returned for unaccepted steps.
- Recovered registration, loot, stock recipes, asset and bilingual key paths for those three blocks and the cell. No cross-owner access, creative bypass in the experiment, loaded chunks forced, generic Forge energy intake, or user-save conversion.
- Private base projector UI for real processing. It escrows two plain copper and one plain polished deepslate; one job moves only in eligible, paid ticks. Stage I needs 200 effective ticks/200 Fold Energy; on completion the owner claims two real substrates. Pausing does not spend energy; cancellation can return unprocessed inputs once, without refunding spent energy. A full inventory blocks a return/claim, without destroying the job. Active work/ready output is persisted and prevents normal owner break. Neither output nor accepts include Hollow-exclusive resources.
- Plain recipe descriptor for later optional JEI display; substrate is not obtainable by a fake crafting-table recipe.

## Not in slice 1

Remote beacon/delivery, three production facility tiers, lawful automatic fuel/generator and anti-conversion audit, white/Orbit/facility power wiring, formal per-world profile/migration, 30/250mB pricing, JEI integration/build, and game launching are not verified here. Existing development archives get **no** format-compatibility promise: unknown energy NBT remains inert. Exact resource ownership, menus and chunk persistence require fresh Forge runtime validation after the source is merged into the intended geometry/print build.

## Verification

`qa/fold-recovery/verify.sh JAVA17_HOME PATH_TO_FORGE_DEVELOPMENT_CLASSPATH_FILE OUTPUT_DIR` does no remote operations and does not start a game. It compiles all production Java except unchanged optional JEI code against cached Minecraft/Forge 1.20.1/47.4.28 official mappings, runs the two logic checks, and parses the complete resource JSON tree. Logic-level restoration tests do not prove disk behavior.

Recorded for this source cut: 28,813 charge/bounds/transfer/rollback checks, 1,209 processing/restart/strict restoration checks, 196 resource JSON files parsed. The mapped Java compile produced only two deprecation notices from the untouched Orbit base. Optional JEI compilation was deliberately omitted; no world or game process was started.
