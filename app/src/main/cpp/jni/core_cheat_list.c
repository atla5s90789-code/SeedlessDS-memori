/*
 * App-side helpers for the custom cheat list, built into the core library so they
 * can reach its cheat structures.
 *
 * The core keeps each entry's "enabled" flag as a pointer into a separate array.
 * Removing an entry shifts both arrays, and adding one may move the flag array,
 * leaving older pointers stale. Repoint them after every change.
 */
#include <stdint.h>
#include <stddef.h>
#include <stdlib.h>
#include <string.h>
#include "hires_runtime.h"
#include "blob_symbols.h"
#include "seedlessds/nds.h"
#include "core/nds_state.h"
#include "frontend/frontend.h"
#include "frontend/cheats/cheats.h"
#include "core_internals.h"

int app_cheats_repair(void);
int app_cheat_rename(int index, const char *name);

int app_cheats_repair(void)
{
    nds_t *machine = FRONTEND->machine;
    cheats_t *cheats;
    uint32_t i;

    if (machine == NULL)
        return -1;
    cheats = &machine->cart.cheats;
    for (i = 0; i < cheats->user_count; i++)
        cheats->user_entries[i].enabled = &cheats->user_flags[i];
    cheats_rebuild_active_list(cheats);
    return cheats_write_user_file(cheats, machine) == 0 ? 0 : -1;
}

int app_cheat_rename(int index, const char *name)
{
    nds_t *machine = FRONTEND->machine;
    cheats_t *cheats;
    char *copy;

    if (machine == NULL || name == NULL)
        return -1;
    cheats = &machine->cart.cheats;
    if (index < 0 || (uint32_t)index >= cheats->user_count)
        return -1;
    copy = strdup(name);
    if (copy == NULL)
        return -1;
    free(cheats->user_entries[index].name);
    cheats->user_entries[index].name = copy;
    return app_cheats_repair();
}
