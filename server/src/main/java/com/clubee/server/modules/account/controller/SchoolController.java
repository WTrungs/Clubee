package com.clubee.server.modules.account.controller;

import com.clubee.server.modules.account.school.Faculty;
import com.clubee.server.modules.account.school.SchoolCatalog;
import com.clubee.server.modules.account.school.SchoolLocation;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/school")
public class SchoolController {

	@GetMapping("/faculties")
	List<Faculty> faculties() {
		return SchoolCatalog.FACULTIES;
	}

	@GetMapping("/locations")
	List<SchoolLocation> locations() {
		return SchoolCatalog.LOCATIONS;
	}

}
