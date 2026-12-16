// PoE2 아틀라스 노드 아이콘 → ~/.poe-gamedata/poe2/atlas-sprites/ (icon-sheet2.mjs). parse-atlas2.mjs 다음에 돈다.
import { buildIconSheet } from "./icon-sheet2.mjs";

await buildIconSheet({ treeFile: "atlas-tree.json", outName: "atlas-sprites", tmpName: "atlas-icons", label: "poe2 atlas sprites" });
