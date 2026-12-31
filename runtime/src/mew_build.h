/* Only a matching executable may use these addresses. See GameImporter.knownBuild. */
#pragma once
#include <stddef.h>
#include <stdint.h>

enum mew_hook {
    MEW_LOG, MEW_TURN, MEW_HOUSECAT, MEW_BOX, MEW_EVENT, MEW_TITLE, MEW_PAUSE, MEW_QUIT,
    MEW_MAKE_SOUND, MEW_PLAY_SOUND, MEW_CLASSES, MEW_EFFECT, MEW_HOOK_COUNT
};

typedef struct {
    uint64_t hooks[MEW_HOOK_COUNT];
    uint64_t place_cat, stats, max_hp, kitten, effects, comfort;
    uint64_t character_vt, corpse_vt, menu_vt, level_vt, turn_vt, house_vt, grid_vt, drag_vt, tactics_vt, mount_vt;
    uint64_t friends, statuses, campaign;
    unsigned menu, level, turn, house, grid, housecat, drag, tactics, mount;
    unsigned selection, prepared, result;
    uint64_t dxt5, tinfl;
    uint64_t malloc, jmp_malloc, realloc, free, jmp_free, strmap_find, memcmp, memmove, snd_gain, snd_mix;    /* w64_jit.c, install_natives */
    uint64_t pressed, pressed_target;               /* "this button has just been pressed", and where the one of picking a tile comes back to */
    unsigned aim, aimed;                            /* in that object: tile and target now, and the ones of the first click with its time */
    uint64_t text_cat, text_set;                    /* mew_texts.c: both or none */
    /* libtess2 (mew_tess.c): the two that are replaced, and five that show that it is the same version of it */
    uint64_t tess_add, tess_run, tess_out, tess_mono, tess_sweep, tess_check, tess_cross;
} MewBuild;

/* mew_collars.c: more classes than the pause menu can draw */
int mew_collars_asked(uint64_t ret);
void mew_collars_fit(uint64_t list);

/* mew_nobody.c: effects of a hit that comes from nobody */
int mew_effect_needs_source(const char *name, size_t len);
int mew_effect_nobody(uint64_t name, uint64_t hit);

extern const MewBuild mew_stable, *mew_build;
/* where the functions that run on the host are: mew_build, or what mew_find_natives found in any other build */
extern const MewBuild *mew_fast;
const MewBuild *mew_identify(uint64_t base, uint32_t size, uint32_t entry_rva, uint32_t timestamp);
/* Only the MEW_NATIVES native functions and the hooks that keep the game from closing (the two sound ones and the classes one), found by their bytes in a build nobody has listed; 0 where
 * not sure. Returns how many of them. */
enum { MEW_NATIVES = 21 };
int mew_find_natives(const uint8_t *text, size_t len, uint64_t va, MewBuild *out);
/* The same for a whole Mewgenics.exe file: the listed build, or one with only what was found. NULL: not readable. */
const MewBuild *mew_build_of(const uint8_t *exe, size_t len);
