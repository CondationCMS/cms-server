package com.condation.cms.core.scheduler;

/*-
 * #%L
 * CMS Core
 * %%
 * Copyright (C) 2023 - 2026 CondationCMS
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 * #L%
 */

import com.condation.cms.api.scheduler.CronJob;
import com.condation.cms.api.scheduler.CronJobContext;
import org.junit.jupiter.api.Test;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SiteCronJobSchedulerTest {

	@Test
	void unscheduleAllRemovesEachOwnedJobOnlyOnce() throws SchedulerException {
		var scheduler = mock(Scheduler.class);
		var site = new SiteCronJobScheduler("demo", scheduler, new CronJobContext());
		var other = new SiteCronJobScheduler("other", scheduler, new CronJobContext());
		var job = mock(CronJob.class);
		String cron = "0 */5 * * * ?";
		site.schedule(cron, "content", job);
		site.schedule(cron, "theme", job);
		other.schedule(cron, "content", job);

		site.unscheduleAll();
		site.unscheduleAll();

		verify(scheduler).deleteJob(JobKey.jobKey("demo-content"));
		verify(scheduler).deleteJob(JobKey.jobKey("demo-theme"));
		verify(scheduler, never()).deleteJob(JobKey.jobKey("other-content"));
	}
}
