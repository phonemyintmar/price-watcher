package com.pm.price_watcher.web;

import com.pm.price_watcher.compare.CompareGroupInput;
import com.pm.price_watcher.compare.CompareGroupService;
import com.pm.price_watcher.compare.CompareGroupView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Compare groups (docs/API.md); `cheapest` is computed on every read. */
@RestController
@RequestMapping("/api/compare-groups")
public class CompareGroupController {

	private final CompareGroupService groups;

	public CompareGroupController(CompareGroupService groups) {
		this.groups = groups;
	}

	@GetMapping
	public List<CompareGroupView> list() {
		return groups.list();
	}

	@PostMapping
	public CompareGroupView create(@RequestBody CompareGroupInput input) {
		return groups.create(input);
	}

	@PutMapping("/{id}")
	public CompareGroupView update(@PathVariable String id, @RequestBody CompareGroupInput input) {
		return groups.update(id, input);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable String id) {
		groups.delete(id);
	}
}
