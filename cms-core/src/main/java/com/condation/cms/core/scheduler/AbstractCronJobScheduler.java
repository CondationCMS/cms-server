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
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.CronScheduleBuilder;
import org.quartz.CronTrigger;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.TriggerBuilder;

/**
 *
 * @author t.marx
 */
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
@Slf4j
public class AbstractCronJobScheduler {

    public static final String DATA_CRONJOB = "cronjob";
    public static final String DATA_CONTEXT = "context";
    
	private final Scheduler scheduler;
	private final CronJobContext context;
	private final Supplier<String> siteId;

	public AbstractCronJobScheduler(Scheduler scheduler, CronJobContext context, SiteProperties siteProperties) {
		this(scheduler, context, siteProperties::id);
	}
	
	protected JobKey schedule(
			String cronExpression, 
			String name, 
			CronJob job, 
			Class<? extends Job> jobClass) {
		
		var identity = "%s-%s".formatted(siteId.get(), name);
		
		JobDataMap data = new JobDataMap();
		data.put(AbstractCronJobScheduler.DATA_CRONJOB, job);
		data.put(AbstractCronJobScheduler.DATA_CONTEXT, context);
		JobDetail jobDetail = JobBuilder
				.newJob(jobClass)
				.withIdentity(identity)
				.usingJobData(data)
				.build();
		
		CronTrigger trigger = TriggerBuilder.newTrigger()
				.withSchedule(CronScheduleBuilder.cronSchedule(cronExpression))
				.startNow()
				.forJob(jobDetail)
				.build();
		
		try {
			scheduler.scheduleJob(jobDetail, trigger);
			return jobDetail.getKey();
		} catch (SchedulerException ex) {
			log.error(null, ex);
			throw new RuntimeException(ex);
		}
	}
	
	protected boolean exists (String name) {
		try {
			return scheduler.checkExists(JobKey.jobKey(name));
		} catch (SchedulerException ex) {
			log.error("", ex);
			throw new RuntimeException(ex);
		}
	}

	
	protected void remove(String name) {
		try {
			scheduler.deleteJob(JobKey.jobKey(name));
		} catch (SchedulerException ex) {
			log.error("", ex);
			throw new RuntimeException(ex);
		}
	}
	
}
