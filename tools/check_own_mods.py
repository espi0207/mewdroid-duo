#!/usr/bin/env python3
"""check_own_mods.py: the five classes of assets/own do not touch what belongs to the game.
A status that the game also uses (a passive, a collar, another class) must not be wiped, counted as if it were ours, or be the parent of one that is."""
import os, re, sys, zipfile
OWN = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../android/app/src/main/assets/own/')
bad = 0
def no(name, what, why):
    global bad; bad += 1; print(f'WRONG {name}: {what} ({why})')
for name in (l.split()[0] for l in open(OWN + 'list.txt')):
    z = zipfile.ZipFile(OWN + name + '.zip'); t = ''
    for f in z.namelist():
        if '/data/' in f and '.gon' in f: t += re.sub(r'//[^\n]*', '', z.read(f).decode('utf-8')) + '\n'
    if name == 'Hacker':        # Good Signal: every ability aimed by the player with a short range has to count the bonus
        for k, b in re.findall(r'(?m)^(Hk\w+) \{\n(.*?)^\}', t, re.S):
            m = re.search(r'\bmax_range (\d+)(\+bonus_range)?', b)
            if m and int(m[1]) < 20 and not m[2] and 'target_mode random_closest_tile' not in b: no(name, k + ' max_range ' + m[1], 'Good Signal promises more range')
    for s in sorted(set(re.findall(r'\bRemoveStatus\s+(\w+)', t))):
        if s in ('LateBloomer', 'DelayedStatusApplication'): no(name, 'RemoveStatus ' + s, 'also wipes the LateBloomer of the game and the dynamite of the Pyromaniac')
        if s == 'StatusAfterXStacks' and name == 'Chef': no(name, 'RemoveStatus ' + s, 'puts the Empty Generator and the Fanny Pack back to zero')
    for k, b in re.findall(r'(?m)^(\w+) \{(.*?)^\}', t, re.S):        # Ammo may count damage (only enemies with a gun carry it), never a recharge
        for s in sorted(set(re.findall(r'\bXIsCountStatusStacks\s+(\w+)', b))):
            if s != 'DybbukManualExitTag' and (s != 'Ammo' or 'cant_cast' in b): no(name, 'recharge counted with ' + s, 'passives and items of the game use it: the card stays locked')
    for m in re.finditer(r'\b(LateBloomer|DelayedStatusApplication|StatusAfterX\w+)\s*\{([^{}]*)', t):
        if re.search(r'\bAddTag\b', m[2]): no(name, m[1] + ' { AddTag }', 'AddTag is not a status: the game shows a warning')
    for s in sorted(set(re.findall(r'\bTempPassiveWhileHasStatus\s*\{\s*status (\w+)', t))):
        if s == 'OverrideBasicAttack': no(name, 'tags hung on ' + s, 'the preview of an attack makes one with no ability in it, and the game closes')
    for s in sorted(set(re.findall(r'\b(\w+)\s*\{[^{}]*\bstack_key\b', t))):
        if not s.startswith('StatusAfterX'): no(name, 'stack_key inside ' + s, 'the game never writes it there, and takes it for a status when it plays the cat itself')
    for s in sorted(set(re.findall(r'\bstatus (CorpseCounter|TransformedAbility|BombRatTurtle|FinalBossHitCountdown\w+)', t))): no(name, 'mark ' + s, 'it does something of its own')
    n = [int(x) for x in re.findall(r'status DybbukManualExitTag\s+stacks (\d+)', t)]
    for x in n:
        if not re.search(r'cant_cast "floor\(X/%d\)-10\*floor\(X/%d\)"' % (x, x * 10), t): no(name, f'recharge {x}', 'no card looks at that digit')
print('the classes keep to their own' if not bad else f'{bad} wrong'); sys.exit(bool(bad))
