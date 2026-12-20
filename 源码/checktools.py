import re
import sys

src = open('src/com/tyxy/agent/Tools.java', encoding='utf-8').read()
known = set()
nb = src[src.index('static final String[] NAMES'):src.index('static final Pattern TAGISH')]
known |= set(re.findall(r'"([a-z0-9_]+)"', nb))
if 'static boolean known' in src:
    kb = src[src.index('static boolean known'):src.index('static String openDirect')]
    known |= set(re.findall(r'n\.equals\("(\w+)"\)', kb))
rb = src[src.index('public static String run('):src.index('public static String describe(')]
run = set(re.findall(r'c\.name\.equals\("(\w+)"\)', rb))
ag = set(re.findall(r'c\.name\.equals\("(\w+)"\)', open('src/com/tyxy/agent/Agent.java', encoding='utf-8').read()))
desc = set(re.findall(r'c\.name\.equals\("(\w+)"\)',
                      src[src.index('public static String describe('):]))

miss = sorted(known - run - ag)
extra = sorted((run | ag) - known)
nodesc = sorted(known - desc - ag)

docs = open('src/com/tyxy/agent/Docs.java', encoding='utf-8').read()
docnames = set()
for m in re.finditer(r'\u2039([a-z][a-z0-9_]*)[ /\u203a]', docs):
    docnames.add(m.group(1))
prompt = open('src/com/tyxy/agent/Agent.java', encoding='utf-8').read()
promptnames = set()
for m in re.finditer(r'\u2039([a-z][a-z0-9_]*)[ /\u203a]', prompt):
    promptnames.add(m.group(1))
PLACE = set(['hint', 'result', 'tag', 'plan', 'steps'])
ghost = sorted((docnames | promptnames) - known - PLACE)

print('工具总数 %d' % len(known))
if ghost:
    print('文档/提示里写了不存在的工具: %s' % ', '.join(ghost))
for x in sorted(known):
    print('  - %s' % x)
if miss:
    print('缺执行分支: %s' % ', '.join(miss))
if extra:
    print('执行了但没登记: %s' % ', '.join(extra))
if nodesc:
    print('缺描述: %s' % ', '.join(nodesc))
if miss or extra or nodesc or ghost:
    sys.exit(1)
print('一致性检查通过')