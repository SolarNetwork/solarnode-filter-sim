/* ==================================================================
 * SimPvlibSupport.java - 15 Dec 2026 6:56:49 am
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;
import net.solarnetwork.domain.datum.Datum;
import net.solarnetwork.node.datum.pvlib.BasePvlibDatumFilterService;

/**
 * Support for the simulator's pvlib filters, the POA Calculator and the PV
 * Expected Power Calculator.
 *
 * <p>
 * Like on a node, the pvlib filters post their calculations to the pvlib server
 * at their Server URL, and run their Command only when it is blank. When the
 * server cannot be reached, or fails, a filter logs the error and leaves the
 * datum unchanged. The simulator records each server call and each command
 * through the run's {@link CommandExecutor}, which runs only allowed commands.
 * </p>
 *
 * @author matt
 * @version 1.0
 */
public final class SimPvlibSupport {

	/** The longest time the simulator waits for a calculation, in seconds. */
	public static final int MAX_COMMAND_TIMEOUT_SECONDS = 60;

	/** The setting key of the calculation timeout. */
	public static final String TIMEOUT_SETTING = "commandTimeoutSeconds";

	/** A filter's own calculation. */
	@FunctionalInterface
	public interface Calculation {

		/**
		 * Run the calculation.
		 *
		 * @param datum
		 *        the datum being filtered
		 * @param options
		 *        the calculation options
		 * @return the result, or {@code null} if the server failed to return
		 *         one
		 */
		@Nullable
		Map<String, ?> calculate(Datum datum, Map<String, String> options);

	}

	private SimPvlibSupport() {
		// not available
	}

	/**
	 * Run a pvlib filter's calculation, recording the server call it makes.
	 *
	 * <p>
	 * A timeout of {@code 0} (wait forever) or over
	 * {@link #MAX_COMMAND_TIMEOUT_SECONDS} is limited to that maximum, so a
	 * server or command cannot hold up a simulation for long. Without a Server
	 * URL, the filter runs its command, which it must pass to the executor
	 * itself.
	 * </p>
	 *
	 * @param filter
	 *        the filter
	 * @param serverPath
	 *        the path of the filter's calculation on the server
	 * @param commandExecutor
	 *        the command executor
	 * @param datum
	 *        the datum being filtered
	 * @param options
	 *        the calculation options
	 * @param calculation
	 *        the filter's own calculation
	 * @return the result, or {@code null} if the server failed to return one
	 * @throws CommandNotAllowedException
	 *         if the command is not allowed
	 * @throws RuntimeException
	 *         if the command fails
	 */
	public static @Nullable Map<String, ?> calculate(BasePvlibDatumFilterService filter,
			String serverPath, CommandExecutor commandExecutor, Datum datum, Map<String, String> options,
			Calculation calculation) {
		final int timeout = filter.getCommandTimeoutSeconds();
		if ( timeout < 1 || timeout > MAX_COMMAND_TIMEOUT_SECONDS ) {
			filter.setCommandTimeoutSeconds(MAX_COMMAND_TIMEOUT_SECONDS);
		}
		final String serverUrl = filter.getServerUrl();
		if ( serverUrl == null ) {
			return calculation.calculate(datum, options);
		}
		return commandExecutor.post(calculationUrl(serverUrl, serverPath), arguments(options),
				() -> calculation.calculate(datum, options));
	}

	/**
	 * Get the URL of a calculation on a pvlib server, as the filters make it.
	 *
	 * @param serverUrl
	 *        the Server URL
	 * @param serverPath
	 *        the path of the calculation
	 * @return the URL
	 */
	private static String calculationUrl(String serverUrl, String serverPath) {
		int end = serverUrl.length();
		while ( end > 0 && serverUrl.charAt(end - 1) == '/' ) {
			end--;
		}
		return serverUrl.substring(0, end) + serverPath;
	}

	/**
	 * Get calculation options as command arguments.
	 *
	 * @param options
	 *        the options
	 * @return the arguments, a name followed by its value
	 */
	private static List<String> arguments(Map<String, String> options) {
		final List<String> result = new ArrayList<>(options.size() * 2);
		for ( Entry<String, String> e : options.entrySet() ) {
			result.add(e.getKey());
			result.add(e.getValue());
		}
		return result;
	}

	/**
	 * Describe how the simulation of a pvlib filter differs from SolarNode.
	 *
	 * <p>
	 * A Timeout of {@code 0} or over {@link #MAX_COMMAND_TIMEOUT_SECONDS} is
	 * limited to that maximum.
	 * </p>
	 *
	 * @param settings
	 *        the filter settings
	 * @return the description, or {@code null} if there are no differences
	 */
	public static @Nullable String limitations(Map<String, String> settings) {
		if ( !timeoutLimited(settings.get(TIMEOUT_SETTING)) ) {
			return null;
		}
		return ("The simulator waits at most %d seconds for the pvlib server or Command to finish, "
				+ "so it uses that instead of the Timeout.").formatted(MAX_COMMAND_TIMEOUT_SECONDS);
	}

	private static boolean timeoutLimited(@Nullable String value) {
		if ( value == null || value.isBlank() ) {
			return false;
		}
		int timeout;
		try {
			timeout = Integer.parseInt(value.trim());
		} catch ( NumberFormatException e ) {
			return false;
		}
		return (timeout < 1 || timeout > MAX_COMMAND_TIMEOUT_SECONDS);
	}

}
