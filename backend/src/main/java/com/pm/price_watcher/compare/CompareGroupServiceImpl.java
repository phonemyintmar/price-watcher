package com.pm.price_watcher.compare;

import com.pm.price_watcher.domain.ItemCategory;
import com.pm.price_watcher.domain.Platform;
import com.pm.price_watcher.item.ItemService;
import com.pm.price_watcher.item.WatchedItem;
import com.pm.price_watcher.persistence.CompareGroupEntity;
import com.pm.price_watcher.persistence.CompareGroupItemEntity;
import com.pm.price_watcher.persistence.CompareGroupItemRepository;
import com.pm.price_watcher.persistence.CompareGroupRepository;
import com.pm.price_watcher.persistence.WatchedItemEntity;
import com.pm.price_watcher.persistence.WatchedItemRepository;
import com.pm.price_watcher.web.BadRequestException;
import com.pm.price_watcher.web.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class CompareGroupServiceImpl implements CompareGroupService {

	private final CompareGroupRepository groups;
	private final CompareGroupItemRepository members;
	private final WatchedItemRepository itemRepository;
	private final ItemService items;

	public CompareGroupServiceImpl(CompareGroupRepository groups, CompareGroupItemRepository members,
			WatchedItemRepository itemRepository, ItemService items) {
		this.groups = groups;
		this.members = members;
		this.itemRepository = itemRepository;
		this.items = items;
	}

	@Override
	@Transactional(readOnly = true)
	public List<CompareGroupView> list() {
		Map<Long, List<Long>> memberIds = members.findAllOrdered().stream().collect(Collectors.groupingBy(
				m -> m.getId().groupId(), Collectors.mapping(m -> m.getId().itemId(), Collectors.toList())));
		Map<Long, WatchedItem> itemsById = itemRepository.findAllById(
						memberIds.values().stream().flatMap(List::stream).collect(Collectors.toSet()))
				.stream().collect(Collectors.toMap(WatchedItemEntity::getId, WatchedItem::from));
		return groups.findAllOrdered().stream().map(group -> view(group,
						memberIds.getOrDefault(group.getId(), List.of()).stream().map(itemsById::get).toList()))
				.toList();
	}

	@Override
	@Transactional
	public CompareGroupView create(CompareGroupInput input) {
		Valid valid = validate(input);
		CompareGroupEntity group = new CompareGroupEntity();
		group.setName(valid.name());
		groups.save(group);
		saveMembers(group.getId(), valid.items());
		return view(group, valid.items());
	}

	@Override
	@Transactional
	public CompareGroupView update(String id, CompareGroupInput input) {
		CompareGroupEntity group = find(id); // 404 before 400, like the frontend mock
		Valid valid = validate(input);
		group.setName(valid.name());
		members.deleteByGroup(group.getId());
		group = groups.save(group); // the delete cleared the persistence context, so re-attach
		saveMembers(group.getId(), valid.items());
		return view(group, valid.items());
	}

	@Override
	@Transactional
	public void delete(String id) {
		groups.delete(find(id)); // members go with it (DB cascade)
	}

	/** Name and members after the frontend mock's validGroupInput checks. */
	private Valid validate(CompareGroupInput input) {
		String name = input.name() == null ? "" : input.name().trim();
		if (name.isEmpty()) {
			throw new BadRequestException(NAME_REQUIRED);
		}
		List<WatchedItem> list = new LinkedHashSet<>(Objects.requireNonNullElse(input.itemIds(), List.<String>of()))
				.stream().map(items::get).toList();
		if (list.size() < MIN_ITEMS) {
			throw new BadRequestException(TOO_FEW_ITEMS);
		}
		if (list.stream().anyMatch(i -> i.platform() == Platform.SHEIN)
				&& list.stream().anyMatch(i -> i.category() != ItemCategory.CLOTHING)) {
			throw new BadRequestException(SHEIN_CLOTHING_ONLY);
		}
		return new Valid(name, list);
	}

	private void saveMembers(long groupId, List<WatchedItem> list) {
		List<CompareGroupItemEntity> rows = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			rows.add(new CompareGroupItemEntity(groupId, Long.parseLong(list.get(i).id()), i));
		}
		members.saveAll(rows);
	}

	private CompareGroupEntity find(String id) {
		try {
			return groups.findById(Long.parseLong(id))
					.orElseThrow(() -> new NotFoundException("Compare group " + id + " not found."));
		} catch (NumberFormatException e) {
			throw new NotFoundException("Compare group " + id + " not found.");
		}
	}

	private static CompareGroupView view(CompareGroupEntity group, List<WatchedItem> list) {
		return new CompareGroupView(String.valueOf(group.getId()), group.getName(),
				list.stream().map(WatchedItem::id).toList(), CompareGroupView.Cheapest.of(list));
	}

	private record Valid(String name, List<WatchedItem> items) {
	}
}
