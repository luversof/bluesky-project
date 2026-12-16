-- PoB-PoE2 의 tree.lua 를 JSON 으로 표준 출력에 쓴다(1.0 트리부터 PoB 가 tree.json 을 싣지 않는다).
-- 사용법: luajit dump-tree2.lua <pob2-src 폴더> <tree.lua>   — common2.mjs 의 loadPobTree 가 부른다.
package.path = arg[1] .. "/runtime/lua/?.lua;" .. package.path
io.write(require("dkjson").encode(dofile(arg[2])))
