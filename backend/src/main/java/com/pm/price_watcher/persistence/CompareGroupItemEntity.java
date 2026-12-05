package com.pm.price_watcher.persistence;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Membership of an item in a compare group; position keeps the group order (gaps allowed after deletes). */
@Entity
@Table(name = "compare_group_item")
@Getter
@Setter
@NoArgsConstructor
public class CompareGroupItemEntity {

	@EmbeddedId
	private Key id;

	private int position;

	public CompareGroupItemEntity(Long groupId, Long itemId, int position) {
		this.id = new Key(groupId, itemId);
		this.position = position;
	}

	/** Composite key (group_id, item_id). */
	@Embeddable
	public record Key(Long groupId, Long itemId) {
	}
}
