package com.clubee.server.modules.account.school;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class SchoolCatalog {

	private static final List<String> COHORTS = List.of("2022", "2023", "2024", "2025");

	public static final List<Faculty> FACULTIES = List.of(
		faculty("f-se", "Công nghệ phần mềm", "KTPM"),
		faculty("f-cs", "Khoa học máy tính", "KHMT"),
		faculty("f-is", "Hệ thống thông tin", "HTTT"),
		faculty("f-ce", "Kỹ thuật máy tính", "KTMT"),
		faculty("f-nc", "Mạng máy tính và truyền thông", "MMTT"),
		faculty("f-ie", "Khoa học và kỹ thuật thông tin", "KHDL"));

	public static final List<SchoolLocation> LOCATIONS = List.of(
		new SchoolLocation("l-hall-a", "Hội trường A", "Hội trường"),
		new SchoolLocation("l-hall-b", "Hội trường B", "Hội trường"),
		new SchoolLocation("l-b1-22", "Phòng B1.22", "Tòa B"),
		new SchoolLocation("l-b2-14", "Phòng B2.14", "Tòa B"),
		new SchoolLocation("l-b3-08", "Phòng B3.08", "Tòa B"),
		new SchoolLocation("l-c1-05", "Phòng C1.05", "Tòa C"),
		new SchoolLocation("l-c2-11", "Phòng C2.11", "Tòa C"),
		new SchoolLocation("l-e-lib", "Thư viện, phòng học nhóm", "Tòa E"),
		new SchoolLocation("l-music", "Phòng tập nhạc tầng 1", "Nhà văn hóa sinh viên"),
		new SchoolLocation("l-club", "Phòng sinh hoạt CLB", "Nhà văn hóa sinh viên"),
		new SchoolLocation("l-yard", "Sân trường", "Ngoài trời"),
		new SchoolLocation("l-sport", "Sân thể thao", "Ngoài trời"),
		new SchoolLocation("l-store", "Kho CLB, tầng trệt", "Nhà văn hóa sinh viên"));

	private SchoolCatalog() {
	}

	public static Optional<Faculty> findFaculty(String facultyId) {
		return FACULTIES.stream().filter(faculty -> faculty.id().equals(facultyId)).findFirst();
	}

	private static Faculty faculty(String id, String name, String code) {
		return new Faculty(id, name,
			COHORTS.stream().flatMap(year -> Stream.of(code + year + ".1", code + year + ".2")).toList());
	}

}
