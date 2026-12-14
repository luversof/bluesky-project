package net.luversof.web.dynamiccrud2.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.ListCrudRepository;

import net.luversof.web.dynamiccrud2.domain.Menu;

/** options 한 칸만 고치기는 {@link MenuQueries} */
public interface MenuRepository extends ListCrudRepository<Menu, UUID>, MenuQueries {

  List<Menu> findByMainMenuIdOrderByDisplayOrderAscNameAsc(UUID mainMenuId);

  Optional<Menu> findByMainMenuIdAndCode(UUID mainMenuId, String code);

  List<Menu> findByDbTableId(UUID dbTableId);
}
