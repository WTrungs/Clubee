package com.clubee.server.modules.attendance.api;

import java.util.Collection;

public record AttendanceTally(long present, long late, long excused, long absent, long total, Double rate) {

	public static final AttendanceTally EMPTY = of(0, 0, 0, 0);

	public static AttendanceTally of(long present, long late, long excused, long absent) {
		long total = present + late + excused + absent;
		long counted = total - excused;
		return new AttendanceTally(present, late, excused, absent, total,
			counted == 0 ? null : (double) (present + late) / counted);
	}

	public static AttendanceTally sum(Collection<AttendanceTally> tallies) {
		return tallies.stream()
			.reduce(EMPTY, (left, right) -> of(left.present + right.present, left.late + right.late,
				left.excused + right.excused, left.absent + right.absent));
	}

}
