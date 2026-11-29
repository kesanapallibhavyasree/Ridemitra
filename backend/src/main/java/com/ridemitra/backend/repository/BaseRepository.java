package com.ridemitra.backend.repository;

import com.ridemitra.backend.entity.BaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * Base Spring Data JPA repository contract for all domain entities.
 *
 * @param <T>  entity type extending {@link BaseEntity}
 * @param <ID> primary key type
 */
@NoRepositoryBean
public interface BaseRepository<T extends BaseEntity, ID> extends JpaRepository<T, ID> {
}
