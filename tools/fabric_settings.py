"""Writes the two Fzzy Config classes of the Fabric version from the settings in AstralConfig.java, and the descriptions
Fzzy looks for from the comments there. Run by build.sh after portfabric.py."""
import json, re, sys
SRC = 'neoforge-1.21.1/src/dev/asterion/astral/AstralConfig.java'
OUT = 'fabric-1.21.1/src/dev/asterion/astral/fabric/fzzy/'
KIND = {'Boolean': 'ValidatedBoolean', 'Int': 'ValidatedInt', 'Double': 'ValidatedDouble'}
TR = '@Translation(prefix = "asterian_astral.settings%s")'
HEAD = '''package dev.asterion.astral.fabric.fzzy;

import dev.asterion.astral.AstralConfig;
import dev.asterion.astral.AstralProjection;
import me.fzzyhmstrs.fzzy_config.annotations.TomlHeaderComment;
import me.fzzyhmstrs.fzzy_config.annotations.Translation;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigSection;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedDouble;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;

/** Made by tools/fabric_settings.py from AstralConfig: do not change it here. */
@TomlHeaderComment(text = "A copy for the settings screen. What counts is config/asterian_astral-%s.toml: change it there, or in the game.")
public class %s extends Config {
    public %s() {
        super(AstralProjection.id("%s"));
    }
'''

def constants(enum):
    """The names of an enum inside a class, given as package.Class.Enum."""
    owner, name = enum.rsplit('.', 1)
    src = open('neoforge-1.21.1/src/' + owner.replace('.', '/') + '.java', encoding='utf-8').read()
    return [c.strip() for c in re.search(r'enum ' + name + r'\s*\{([^};]*)', src)[1].split(',')]

def main():
    s = open(SRC, encoding='utf-8').read()
    types = {}
    for t, names in re.findall(r'public static final ModConfigSpec\.(\w+?)Value(?:<[^>]+>)? ([A-Z_0-9, ]+);', s):
        for n in names.split(','): types[n.strip()] = t
    enums = dict(re.findall(r'EnumValue<([^>]+)> (\w+);', s))
    enums = {v: k for k, v in enums.items()}
    groups, which, path = {'server': {}, 'client': {}}, None, None
    for m in re.finditer(r'\b([sc])\.push\("(\w+)"\)|([A-Z_0-9]+) = ([sc])\.(?:(?!;\n).)*?\.define(?:InRange|Enum)?\("(\w+)"', s, re.S):
        if m[2]: path = groups['server' if m[1] == 's' else 'client'].setdefault(m[2], [])
        else: path.append((m[3], m[5]))
    found = {c for g in groups.values() for l in g.values() for c, _ in l}
    assert found == set(types), ('settings missed', set(types) ^ found)

    def field(const, name, group):
        t = types[const]
        if t == 'Enum':
            k = name[0].upper() + name[1:]
            return (f'{TR % ("." + group)}\n    public ValidatedEnum<{k}> {name} = new ValidatedEnum<>({k}.valueOf(AstralConfig.{const}.getDefault().name()));\n\n'
                    f'    /** {enums[const].rsplit(".", 1)[1]} of FlightPose, with names to read. */\n    public enum {k} implements me.fzzyhmstrs.fzzy_config.util.EnumTranslatable {{\n'
                    f'        {", ".join(constants(enums[const]))};\n\n        @Override\n        public String prefix() {{\n            return "asterian_astral.settings.{group}.{name}";\n        }}\n    }}')
        return f'{TR % ("." + group)}\n    public {KIND[t]} {name} = FzzySettings.of(AstralConfig.{const});'

    import os
    os.makedirs(OUT, exist_ok=True)
    b = HEAD % ('client', 'VisualSettings', 'VisualSettings', 'visuals')
    for c, n in groups['client']['client']: b += '\n    ' + field(c, n, 'client') + '\n'
    b += '''
    @Override
    public void onUpdateClient() {
        FzzySettings.push(this, AstralConfig.CLIENT_SPEC);
    }
}
'''
    open(OUT + 'VisualSettings.java', 'w', encoding='utf-8', newline='\n').write(b)
    b = HEAD % ('server', 'PowerSettings', 'PowerSettings', 'abilities')
    for g, l in groups['server'].items():
        k = g[0].upper() + g[1:]
        b += f'\n    {TR % ""}\n    public {k} {g} = new {k}();\n\n    public static class {k} extends ConfigSection {{\n'
        b += '\n'.join('        ' + field(c, n, g).replace('\n    ', '\n        ') for c, n in l) + '\n    }\n'
    b += '''
    @Override
    public int defaultPermLevel() {
        return 2;
    }

    /** From the title screen, or in a world of your own. On someone else's server these are not yours to keep. */
    @Override
    public void onUpdateClient() {
        if (FzzySettings.own.getAsBoolean()) FzzySettings.push(this, AstralConfig.SERVER_SPEC);
    }

    @Override
    public void onUpdateServer(net.minecraft.server.level.ServerPlayer by) {
        FzzySettings.push(this, AstralConfig.SERVER_SPEC);
        dev.asterion.astral.fabric.ServerHooks.tellAll(by.server);
    }
}
'''
    open(OUT + 'PowerSettings.java', 'w', encoding='utf-8', newline='\n').write(b)
    print('settings:', len(found), 'in', len(groups['server']) + 1, 'groups')

def lang(path):
    d = json.load(open(path, encoding='utf-8'))
    p = 'asterian_astral.configuration.'
    src, q, group = open(SRC, encoding='utf-8').read(), 'asterian_astral.settings.', None
    for m in re.finditer(r'\b[sc]\.push\("(\w+)"\)|[A-Z_0-9]+ = [sc]\.((?:(?!;\n).)*?)\.define(?:InRange|Enum)?\("(\w+)"', src, re.S):
        if m[1]:
            group = m[1]
            d[q + group] = d[p + group]
            continue
        k = q + group + '.' + m[3]
        d[k] = d[p + re.search(r'translation\(key\("(\w+)"', m[2])[1]]
        said = re.search(r'comment\((.*?)\)\s*\.translation', m[2], re.S)
        if said: d[k + '.desc'] = ' '.join(json.loads('"' + t + '"').strip() for t in re.findall(r'"((?:[^"\\]|\\.)*)"', said[1]))
    for enum, const in re.findall(r'EnumValue<([^>]+)> (\w+);', src):
        name = re.search(const + r' = .*?defineEnum\("(\w+)"', src, re.S)[1]
        for c in constants(enum): d[q + 'client.' + name + '.' + c] = c.replace('_', ' ').capitalize()
    d['asterian_astral.abilities'] = 'Abilities'
    d['asterian_astral.visuals'] = d.get(p + 'section.asterian.astral.client.toml')
    d['asterian_astral.title'] = d.get(p + 'title')
    json.dump(d, open(path, 'w', encoding='utf-8', newline='\n'), ensure_ascii=False, indent=2)

if __name__ == '__main__': lang(sys.argv[1]) if len(sys.argv) > 1 else main()
