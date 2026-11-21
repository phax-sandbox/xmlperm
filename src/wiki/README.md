# Wiki generator

Generates the mutator pages of the wiki (`../xmlperm.wiki`, `Mutators*.md`): every example of `examples.py` is run
through the command line client, and the created documents, the derived expectations and the phoxtrot verdicts are
inserted into the pages. The texts are in `prose.py`, the parameter tables come from `xmlperm mutators`.

```bash
mvn clean install                # builds the shaded CLI JAR
python3 src/wiki/run.py          # runs all examples (or only the named ones) into src/wiki/target
python3 src/wiki/pages.py        # writes the pages into ../xmlperm.wiki
```

When a mutator or parameter changes, add or adapt its example and text, and regenerate. All other wiki pages are
written by hand.
