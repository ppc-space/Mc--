# Tiered generator accounting core, not an enabled machine

The historical verified design uses 8/16/32 Fold Energy per useful tick and maximum internal buffers of 400/800/1600. Every real fuel chip yields exactly 400 at all tiers. This offline reconstruction holds up to 64 physical chips in an escrow queue; pausing retains partially consumed energy but can return only untouched chips. Full buffers, unavailable sinks or failed materials transfers do not produce or lose charge. Saving and restoring the arithmetic state respects caps; corruption is rejected rather than producing free fuel.

No fixture item/recipe, no production block, no admin command and no server callback is supplied here. A higher tier does not increase per-chip yield. A later actual world adapter must escrow only genuine audited outputs and attach to real same-owner loaded storage exactly once, and formal rules must prevent reopening an old world toggled back to free production. The prior real combined source checkpoint is unchanged.

Verified on this new branch: 77,819 queue, pause, malformed snapshot, restore and conservation assertions across tiers. Full Forge mapped source with official optional JEI API compiled, without launching a game or touching a save.
