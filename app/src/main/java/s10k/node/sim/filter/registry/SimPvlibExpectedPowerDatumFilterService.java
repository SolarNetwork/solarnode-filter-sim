/* ==================================================================
 * SimPvlibExpectedPowerDatumFilterService.java - 15 Dec 2026 6:56:49 am
 *
 * Copyright 2026 SolarNetwork.net Dev Team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ==================================================================
 */

package s10k.node.sim.filter.registry;

import java.time.InstantSource;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.solarnetwork.domain.datum.Datum;
import net.solarnetwork.node.datum.pvlib.PvlibExpectedPowerDatumFilterService;
import net.solarnetwork.node.service.DatumMetadataService;
import net.solarnetwork.node.service.MetadataService;
import net.solarnetwork.service.OptionalService;
import net.solarnetwork.service.OptionalService.OptionalFilterableService;

/**
 * The PV Expected Power Calculator filter, recording its server calls and
 * running its command through a {@link CommandExecutor}.
 *
 * <p>
 * Like on a node, the filter posts its options to the pvlib server at its
 * Server URL, or runs its command when that is blank. The executor records each
 * server call, and only runs allowed commands, recording each one. A timeout of
 * {@code 0} (wait forever) or over
 * {@link SimPvlibSupport#MAX_COMMAND_TIMEOUT_SECONDS} is limited to that
 * maximum, so a calculation cannot hold up a simulation for long.
 * </p>
 *
 * @author matt
 * @version 1.0
 */
public class SimPvlibExpectedPowerDatumFilterService extends PvlibExpectedPowerDatumFilterService {

	/** The path of the filter's calculation on the pvlib server. */
	private static final String SERVER_PATH = "/pv-expected-power";

	private final CommandExecutor commandExecutor;

	/**
	 * Constructor.
	 *
	 * @param clock
	 *        the clock
	 * @param objectMapper
	 *        the object mapper to parse command results with
	 * @param datumMetadataService
	 *        the datum metadata service
	 * @param characteristicsMetadataService
	 *        the PV characteristics metadata service tracker
	 * @param commandExecutor
	 *        the command executor
	 */
	public SimPvlibExpectedPowerDatumFilterService(InstantSource clock, ObjectMapper objectMapper,
			OptionalService<DatumMetadataService> datumMetadataService,
			OptionalFilterableService<MetadataService> characteristicsMetadataService,
			CommandExecutor commandExecutor) {
		super(clock, objectMapper, datumMetadataService, characteristicsMetadataService);
		this.commandExecutor = commandExecutor;
	}

	@Override
	protected @Nullable Map<String, ?> calculate(Datum datum, Map<String, String> options) {
		return SimPvlibSupport.calculate(this, SERVER_PATH, commandExecutor, datum, options,
				super::calculate);
	}

	@Override
	protected Map<String, ?> executeCommand(List<String> cmd) {
		return commandExecutor.execute(cmd, super::executeCommand);
	}

}
