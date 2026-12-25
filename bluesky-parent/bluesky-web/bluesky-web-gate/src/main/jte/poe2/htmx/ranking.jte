@import java.util.List
@import net.luversof.web.gate.poe.dto.PoeGemRank

@param List<PoeGemRank> ranking = java.util.List.of()
@param String rankingPatch = ""
@param java.util.List<String> seasons = java.util.List.of()
@param String season = ""
@param String against = ""
@param String againstPatch = ""
@param java.util.Map<String, net.luversof.web.gate.poe.RankCompare.Change> changes = java.util.Map.of()
@param java.util.Map<String, java.util.List<net.luversof.web.gate.poe.dto.PoeJobStatus.SpecChange>> specChanges = java.util.Map.of()

<%-- PoE2 젬 DPS 랭킹 표 — PoE1 과 같은 공용 poe/simRankingTable --%>
@template.poe.simRankingTable(game = "poe2", ranking = ranking, rankingPatch = rankingPatch, seasons = seasons, season = season,
	against = against, againstPatch = againstPatch, changes = changes, specChanges = specChanges)
