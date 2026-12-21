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


import com.condation.cms.api.SiteProperties;
import com.condation.cms.api.scheduler.CronJob;
import com.condation.cms.api.scheduler.CronJobContext;
import com.condation.cms.api.scheduler.CronJobScheduler;
import lombok.extern.slf4j.Slf4j;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.quartz.JobKey;
import org.quartz.Scheduler;

/**
 *
 * @author t.marx
 */
@Slf4j
public class SiteCronJobScheduler extends AbstractCronJobScheduler implements CronJobScheduler {

	private final Set<JobKey> jobs = ConcurrentHashMap.newKeySet();

	/** Remove only jobs successfully scheduled by this particular VHost. */
	public void unscheduleAll() {
		var iterator = jobs.iterator();
		while (iterator.hasNext()) {
			super.remove(iterator.next().getName());
			iterator.remove();
		}
	}

	public SiteCronJobScheduler(Scheduler scheduler, CronJobContext context, SiteProperties siteProperties) {
		super(scheduler, context, siteProperties);
	}

	public SiteCronJobScheduler(String siteId, Scheduler scheduler, CronJobContext context) {
		super(scheduler, context, () -> siteId);
	}
	
	@Override
	public void schedule(String cronExpression, String name, CronJob job) {
		jobs.add(super.schedule(cronExpression, name, job, DefaultCronJobRunner.class));
	}

	@Override
	public void remove(String name) {
		super.remove(name);
	}
	
	@Override
	public boolean exists(String name) {
		return super.exists(name);
	}
	
}
