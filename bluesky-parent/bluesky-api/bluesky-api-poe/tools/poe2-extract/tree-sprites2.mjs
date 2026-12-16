// PoE2 패시브 트리 노드 아이콘 → ~/.poe-gamedata/poe2/tree-sprites/ (icon-sheet2.mjs). parse-tree2.mjs 다음에 돈다.
import { buildIconSheet } from "./icon-sheet2.mjs";

await buildIconSheet({ treeFile: "passive-tree.json", outName: "tree-sprites", tmpName: "tree-icons", label: "poe2 tree sprites" });
