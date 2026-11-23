package com.company.brehon.mapper;

/**
 * Base mapper interface defining standard mapping contracts between entities and DTOs.
 *
 * @param <E> Entity type
 * @param <D> DTO / Response type
 */
public interface BaseMapper<E, D> {

    /**
     * Maps a DTO to its corresponding entity.
     *
     * @param dto the DTO to map
     * @return mapped entity
     */
    E toEntity(D dto);

    /**
     * Maps an entity to its corresponding DTO representation.
     *
     * @param entity the entity to map
     * @return mapped DTO
     */
    D toDTO(E entity);

    /**
     * Maps an entity to its response DTO. Defaults to {@link #toDTO(Object)}.
     *
     * @param entity the entity to map
     * @return mapped response DTO
     */
    default D toResponse(E entity) {
        return toDTO(entity);
    }
}
