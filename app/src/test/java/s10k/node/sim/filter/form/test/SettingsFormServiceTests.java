/* ==================================================================
 * SettingsFormServiceTests.java - 18 Oct 2026 12:25:01 pm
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

package s10k.node.sim.filter.form.test;

import static org.assertj.core.api.BDDAssertions.from;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import s10k.node.sim.filter.domain.SettingField;
import s10k.node.sim.filter.domain.SettingField.Type;
import s10k.node.sim.filter.domain.SettingOption;
import s10k.node.sim.filter.domain.SettingProblem;
import s10k.node.sim.filter.domain.SettingsForm;
import s10k.node.sim.filter.domain.SettingsFormRequest;
import s10k.node.sim.filter.domain.SimulationMessage;
import s10k.node.sim.filter.form.SettingsFormService;
import s10k.node.sim.filter.registry.FilterTypeRegistry;
import s10k.node.sim.filter.registry.StandardDatumSourceTypes;
import s10k.node.sim.filter.registry.StandardFilterTypes;
import s10k.node.sim.filter.sim.SimulationException;
import net.solarnetwork.common.expr.spel.SpelExpressionService;

/**
 * Test cases for the {@link SettingsFormService} class.
 *
 * @author matt
 * @version 1.1
 */
public class SettingsFormServiceTests {

	private static final String SPEL = SpelExpressionService.class.getName();

	private SettingsFormService service;

	@BeforeEach
	public void setup() {
		service = new SettingsFormService(new FilterTypeRegistry(StandardFilterTypes.definitions()),
				new SpelExpressionService());
	}

	private SettingsForm form(String factoryUid, String... keysAndValues) {
		Map<String, String> settings = new LinkedHashMap<>();
		for ( int i = 0; i < keysAndValues.length; i += 2 ) {
			settings.put(keysAndValues[i], keysAndValues[i + 1]);
		}
		return service.form(new SettingsFormRequest(factoryUid, settings), Locale.ENGLISH);
	}

	/**
	 * Find a field by key, searching groups too.
	 */
	private static SettingField field(List<SettingField> fields, String key) {
		for ( SettingField f : fields ) {
			if ( key.equals(f.key()) ) {
				return f;
			}
			if ( f.fields() != null ) {
				SettingField result = field(f.fields(), key);
				if ( result != null ) {
					return result;
				}
			}
		}
		return null;
	}

	/**
	 * Get the keys of all fields, searching groups too.
	 */
	private static List<String> keys(List<SettingField> fields) {
		List<String> result = new ArrayList<>();
		for ( SettingField f : fields ) {
			if ( f.key() != null ) {
				result.add(f.key());
			}
			if ( f.fields() != null ) {
				result.addAll(keys(f.fields()));
			}
		}
		return result;
	}

	@Test
	public void expression() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.EXPRESSION, "uid", "EXP", "expressionConfigsCount",
				"1", "expressionConfigs[0].name", "kw", "expressionConfigs[0].expression",
				"watts / 1000.0");

		// THEN
		// @formatter:off
		then(form.fields())
			.as("Status left out, then the base filter settings, then the expressions list")
			.extracting(SettingField::key)
			.containsExactly("uid", "groupUid", "sourceId", "requiredOperationalMode", "requiredTag",
					"expressionConfigs")
			;
		then(form.fields().getFirst())
			.as("Value from settings")
			.returns("Service Name", from(SettingField::label))
			.returns("EXP", from(SettingField::value))
			.returns("", from(SettingField::defaultValue))
			;
		then(form.problems())
			.as("All settings applied")
			.isEmpty()
			;

		SettingField list = form.fields().getLast();
		then(list)
			.as("Expressions dynamic list")
			.returns(Type.Group, from(SettingField::type))
			.returns("Expressions", from(SettingField::label))
			.returns(true, from(SettingField::dynamic))
			.returns("expressionConfigsCount", from(SettingField::countKey))
			;
		then(list.fields())
			.as("One list item")
			.hasSize(1)
			.first()
			.as("Item is a group without a key")
			.returns(Type.Group, from(SettingField::type))
			.returns(null, from(SettingField::key))
			;
		then(list.fields().getFirst().fields())
			.as("Item labels from the Item messages, with values from settings or defaults")
			.extracting(SettingField::key, SettingField::type, SettingField::label, SettingField::value)
			.containsExactly(
					tuple("expressionConfigs[0].name", Type.Text, "Property", "kw"),
					tuple("expressionConfigs[0].datumPropertyTypeKey", Type.Select, "Property Type", "i"),
					tuple("expressionConfigs[0].expression", Type.TextArea, "Expression", "watts / 1000.0"),
					tuple("expressionConfigs[0].expressionServiceId", Type.Select, "Expression Language", ""))
			;
		then(field(form.fields(), "expressionConfigs[0].expressionServiceId").options())
			.as("Expression language choices include none and the injected expression service")
			.extracting(SettingOption::value)
			.containsExactly("", SPEL)
			;
		then(field(form.fields(), "expressionConfigs[0].expression").description())
			.as("Description formatted with the setting's description arguments")
			.contains("Expression-Languages")
			.doesNotContain("{0}")
			;
		// @formatter:on
	}

	@Test
	public void problems() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.THROTTLE, "frequencySeconds", "abc", "foo", "bar");

		// THEN
		// @formatter:off
		then(form.problems())
			.as("Problems reported for the invalid and unknown settings")
			.extracting(SettingProblem::key, SettingProblem::code)
			.containsExactlyInAnyOrder(
					tuple("frequencySeconds", SimulationMessage.CODE_INVALID_SETTING),
					tuple("foo", SimulationMessage.CODE_UNKNOWN_SETTING))
			;
		then(field(form.fields(), "frequencySeconds"))
			.as("Invalid value still shown")
			.returns("abc", from(SettingField::value))
			;
		// @formatter:on
	}

	@Test
	public void toggle() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.SPLIT, "swallowInput", "0", "persist", "yes");

		// THEN
		// @formatter:off
		then(field(form.fields(), "swallowInput"))
			.as("Toggle value normalized to its off value")
			.returns(Type.Toggle, from(SettingField::type))
			.returns("false", from(SettingField::value))
			.returns("true", from(SettingField::defaultValue))
			.returns("true", from(SettingField::trueValue))
			.returns("false", from(SettingField::falseValue))
			;
		then(field(form.fields(), "persist"))
			.as("Toggle value normalized to its on value")
			.returns("true", from(SettingField::value))
			;
		then(field(form.fields(), "propertySourceMappings[0].replacement"))
			.as("No list items without a count")
			.isNull()
			;
		// @formatter:on
	}

	@Test
	public void unformattedDescription() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.SPLIT, "propertySourceMappingsCount", "1");

		// THEN
		// @formatter:off
		then(field(form.fields(), "propertySourceMappings[0].replacement").description())
			.as("Description without arguments not formatted, so its braces are kept")
			.contains("{p}", "{1}")
			;
		// @formatter:on
	}

	@Test
	public void chain() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.CHAIN, "uid", "Chain - Main", "transformUidsCount",
				"2", "transformUids[0]", "EXP", "transformUids[1]", "THROTTLE");

		// THEN
		// @formatter:off
		SettingField filters = field(form.fields(), "transformUids");
		then(filters)
			.as("Chain filter list is read-only, because the simulator manages it")
			.returns(true, from(SettingField::readOnly))
			.returns(true, from(SettingField::dynamic))
			;
		then(filters.fields())
			.as("Filter labels number the filters from 1")
			.extracting(SettingField::label, SettingField::value, SettingField::readOnly,
					SettingField::relatedServiceFilter)
			.containsExactly(
					tuple("1", "EXP", true,
							"(&(objectClass=net.solarnetwork.service.DatumFilterService)(role=user))"),
					tuple("2", "THROTTLE", true,
							"(&(objectClass=net.solarnetwork.service.DatumFilterService)(role=user))"))
			;
		// @formatter:on
	}

	@Test
	public void nestedLists() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.INSTRUCTOR, "instructorConfigsCount", "1",
				"instructorConfigs[0].instructionsCount", "1",
				"instructorConfigs[0].instructions[0].parametersCount", "2");

		// THEN
		// @formatter:off
		then(field(form.fields(), "instructorConfigs[0].instructions[0].parameters"))
			.as("Nested dynamic list")
			.returns("Instruction Parameters", from(SettingField::label))
			.returns(true, from(SettingField::dynamic))
			.returns("instructorConfigs[0].instructions[0].parametersCount",
					from(SettingField::countKey))
			;
		then(field(form.fields(), "instructorConfigs[0].instructions[0].parameters[1].name"))
			.as("Nested list item label from the Item message")
			.returns("Parameter Name", from(SettingField::label))
			;
		// @formatter:on
	}

	@Test
	public void statusLeftOut() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.DOWNSAMPLE, "sampleDurationSecs", "60");

		// THEN
		// @formatter:off
		then(keys(form.fields()))
			.as("Runtime status titles left out")
			.doesNotContain("status")
			.startsWith("uid")
			;
		then(form.limitation())
			.as("No simulation limitation, as Downsample follows the simulated clock")
			.isNull()
			;
		// @formatter:on
	}

	@Test
	public void transientSetting() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.VIRTUAL_METER, "virtualMeterConfigsCount", "1",
				"virtualMeterConfigs[0].config", "1000");

		// THEN
		// @formatter:off
		then(field(form.fields(), "virtualMeterConfigs[0].config"))
			.as("Transient setting flagged, with its value from settings")
			.returns("Reading Value", from(SettingField::label))
			.returns(true, from(SettingField::transientSetting))
			.returns("1000", from(SettingField::value))
			;
		then(field(form.fields(), "virtualMeterConfigs[0].name"))
			.as("Other settings are not transient")
			.returns(false, from(SettingField::transientSetting))
			;
		// @formatter:on
	}

	@Test
	public void poaCalculator() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.PVLIB_POA, "uid", "POA");

		// THEN
		// @formatter:off
		then(field(form.fields(), "lat"))
			.as("Shared setting label from the pvlib base class message source")
			.returns("Latitude", from(SettingField::label))
			;
		then(field(form.fields(), "serverUrl"))
			.as("Server URL from pvlib 2.5")
			.returns("Server URL", from(SettingField::label))
			.returns("http://127.0.0.1:8099", from(SettingField::defaultValue))
			;
		then(field(form.fields(), "command"))
			.as("Default command where the sn-pvlib package installs it on a node")
			.returns("/var/lib/solarnode/bin/ghi-to-poa", from(SettingField::defaultValue))
			.returns("Command", from(SettingField::label))
			;
		then(field(form.fields(), "commandTimeoutSeconds"))
			.as("Timeout of the command or server, from pvlib 2.5")
			.returns("60", from(SettingField::defaultValue))
			.returns("Timeout", from(SettingField::label))
			;
		then(form.limitation())
			.as("No limitation, as the simulator uses the Server URL like a node")
			.isNull()
			;
		// @formatter:on
	}

	@Test
	public void poaCalculator_timeoutLimited() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.PVLIB_POA, "uid", "POA", "serverUrl", "",
				"commandTimeoutSeconds", "0");

		// THEN
		// @formatter:off
		then(field(form.fields(), "serverUrl"))
			.as("Blank Server URL from the settings")
			.returns("", from(SettingField::value))
			;
		then(form.limitation())
			.as("Waiting forever is limited")
			.contains("at most 60 seconds", "instead of the Timeout")
			;
		// @formatter:on
	}

	@Test
	public void expectedPowerCalculator() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.PVLIB_EXPECTED_POWER, "uid", "PV",
				"inverterEfficiencyCurveValue", "10=96.2, 50=98.1, 100=97.8");

		// THEN
		// @formatter:off
		then(keys(form.fields()))
			.as("The readings, then the array, then the modules and inverter, then the calculation")
			.containsSubsequence("ghiPropertyName", "poaPropertyName", "poaBackPropertyName",
					"tempAirPropertyName", "powerPropertyName", "lat", "tilt", "pdc0",
					"rackingName", "inverterEfficiency", "inverterEfficiencyCurveValue",
					"lossPercent", "lossLowLightPercent", "lossWiringPercent", "serverUrl",
					"command", "commandTimeoutSeconds", "powerResultKey")
			;
		then(form.fields())
			.as("Labels from the filter's and the pvlib base class message sources")
			.filteredOn(f -> List.of("poaBackPropertyName", "lossLowLightPercent",
					"lossWiringPercent", "inverterEfficiencyCurveValue", "lat", "serverUrl",
					"commandTimeoutSeconds").contains(f.key()))
			.extracting(SettingField::key, SettingField::label)
			.containsExactly(
					tuple("poaBackPropertyName", "Rear POA Property"),
					tuple("lat", "Latitude"),
					tuple("inverterEfficiencyCurveValue", "Inverter Efficiency Curve"),
					tuple("lossLowLightPercent", "Low-Light Loss Percent"),
					tuple("lossWiringPercent", "Wiring Loss Percent"),
					tuple("serverUrl", "Server URL"),
					tuple("commandTimeoutSeconds", "Timeout"))
			;
		then(field(form.fields(), "command"))
			.as("Default command where the sn-pvlib package installs it on a node")
			.returns("/var/lib/solarnode/bin/pv-expected-power", from(SettingField::defaultValue))
			;
		then(field(form.fields(), "powerPropertyName"))
			.as("Default power property")
			.returns("watts_expected", from(SettingField::defaultValue))
			;
		then(field(form.fields(), "inverterEfficiencyCurveValue"))
			.as("Curve value from the settings")
			.returns("10=96.2, 50=98.1, 100=97.8", from(SettingField::value))
			;
		then(field(form.fields(), "rackingName").options())
			.as("Racking menu titles from the filter's message source")
			.extracting(SettingOption::value, SettingOption::label)
			.contains(
					tuple("open_rack_glass_polymer", "Open rack, glass-polymer modules"),
					tuple("close_mount_glass_glass", "Close roof mount, glass-glass modules"))
			;
		then(form.problems())
			.as("No problems")
			.isEmpty()
			;
		then(form.limitation())
			.as("No limitation, as the simulator uses the Server URL like a node")
			.isNull()
			;
		// @formatter:on
	}

	@Test
	public void metricHarvester() {
		// WHEN
		SettingsForm form = form(StandardFilterTypes.METRIC_HARVESTER, "uid", "MH",
				"propertyConfigsCount", "1");

		// THEN
		// @formatter:off
		then(field(form.fields(), "propertyConfigs[0].metricName"))
			.as("Property config label from the prefixed message source")
			.extracting(SettingField::label)
			.asString()
			.isNotBlank()
			.isNotEqualTo("propertyConfigs[0].metricName")
			;
		// @formatter:on
	}

	@Test
	public void datumSource() {
		// WHEN
		SettingsForm form = form(StandardDatumSourceTypes.MOCK_BATTERY, "schedule", "30000",
				"jobService.datumDataSource.sourceId", "battery/1",
				"jobService.datumDataSource.targetPowerRateControlId", "battery/rate",
				"jobService.datumDataSource.socControlId", "battery/{socControl:soc}", "foo", "bar");

		// THEN
		// @formatter:off
		then(form.fields())
			.as("The job's schedule first, then the datum source's settings with the job's prefixes")
			.first()
			.returns(Type.Cron, from(SettingField::type))
			.returns("schedule", from(SettingField::key))
			.returns("Schedule", from(SettingField::label))
			.returns("30000", from(SettingField::value))
			.returns(StandardDatumSourceTypes.DEFAULT_SCHEDULE, from(SettingField::defaultValue))
			;
		then(keys(form.fields()))
			.as("Runtime status title left out")
			.doesNotContain("jobService.datumDataSource.status")
			.contains("jobService.datumDataSource.sourceId")
			;
		then(field(form.fields(), "jobService.datumDataSource.sourceId"))
			.as("Label from the datum source's message source, through the job's")
			.returns("Source ID", from(SettingField::label))
			.returns("battery/1", from(SettingField::value))
			;
		then(form.problems())
			.as("Unknown setting reported for the datum source")
			.extracting(SettingProblem::key, SettingProblem::message)
			.containsExactly(tuple("foo", "The datum source has no setting foo."))
			;
		then(form.controlIds())
			.as("Control IDs of the datum source, with placeholders resolved")
			.containsExactly("battery/rate", "battery/soc")
			;
		// @formatter:on
	}

	@Test
	public void datumSourceStatusTitles() {
		// WHEN
		SettingsForm fixed = form(StandardDatumSourceTypes.FIXED,
				"jobService.datumDataSource.touMetadataPath", "/pm/tou");
		SettingsForm tou = form(StandardDatumSourceTypes.TOU);

		// THEN
		// @formatter:off
		then(keys(fixed.fields()))
			.as("Fixed Data status titles left out")
			.doesNotContain("jobService.datumDataSource.datumStatus",
					"jobService.datumDataSource.touStatus")
			;
		then(fixed.limitation())
			.as("Time zone limitation for a TOU schedule")
			.contains("time zone")
			;
		then(fixed.controlIds())
			.as("No control IDs for a datum source without controls")
			.isNull()
			;
		then(keys(tou.fields()))
			.as("TOU status title left out")
			.doesNotContain("jobService.datumDataSource.status")
			.startsWith("schedule")
			;
		// @formatter:on
	}

	@Test
	public void invoker() {
		// WHEN
		SettingsForm form = form("net.solarnetwork.node.datum.opmode.invoker", "uid", "Boost",
				"operationalMode", "boost", "configurationsCount", "1", "configurations[0].uid", "Meter",
				"foo", "bar");

		// THEN
		// @formatter:off
		then(keys(form.fields()))
			.as("The invoker's settings, without its status title")
			.containsExactly("uid", "groupUid", "operationalMode", "configurations",
					"configurations[0].uid", "configurations[0].groupUid",
					"configurations[0].datumType", "configurations[0].schedule",
					"configurations[0].persist")
			;
		then(field(form.fields(), "operationalMode"))
			.as("Label from the invoker's message source")
			.returns("Mode", from(SettingField::label))
			.returns("boost", from(SettingField::value))
			;
		then(field(form.fields(), "configurations[0].schedule"))
			.as("Schedule default from the invoker")
			.returns("Schedule", from(SettingField::label))
			.returns("0/15 * * * * ?", from(SettingField::defaultValue))
			;
		then(form.problems())
			.as("Unknown setting reported for the invoker")
			.extracting(SettingProblem::key, SettingProblem::message)
			.containsExactly(tuple("foo", "The invoker has no setting foo."))
			;
		// @formatter:on
	}

	@Test
	public void unsupportedFilterType() {
		// THEN
		// @formatter:off
		thenThrownBy(() -> form("net.solarnetwork.node.datum.filter.example"))
			.as("Unsupported filter type")
			.isInstanceOf(SimulationException.class)
			.hasMessageContaining("not supported")
			;
		// @formatter:on
	}

}
