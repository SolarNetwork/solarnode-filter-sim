# SolarNode Filter Simulator

The SolarNode Filter Simulator is a web application for designing and testing SolarNode
[Datum Filter][datum-filters] configurations without a SolarNode:

 * build a filter chain on a canvas, starting from the main filter chain on the Datum Queue,
   including nested chains
 * configure each filter with the same settings SolarNode provides
 * simulate the node's controls and Control Conductors, which filters like the Control Updater
   and Instructor use
 * run sample datum through the chain, and see how each filter transformed them
 * poll simulated datum sources, like a Mock Energy Meter or Mock Battery, on their schedules,
   and while an operational mode is active with Operational Mode Invokers
 * record the datum a real SolarNode captures, as they arrive, to use as sample datum
 * see the route each datum took through the filters, drawn on the canvas
 * download the execution flow as a stand-alone HTML report
 * download the datum that the execution processed as JSON or CSV
 * export the configuration as a SolarNode settings CSV file, or import an existing one
 * save the whole simulation, with its inputs, to a file to share it or open it in another
   browser

The simulator runs the real SolarNode filter code so filters behave the same as they do on a node.

# Running

The simulator is a single application that serves its web UI over HTTP. Once it is running,
visit the URL it prints in a desktop web browser. The native executable listens on port `2008` by
default, and the JVM build (`bootRun`) on port `8080`.

To build and run from source:

```sh
./gradlew :solarnode-filter-sim-app:bootRun --console=plain
```

To run the native executable (see [README-Developers.md](README-Developers.md) for how to build
it):

```sh
./app/build/native/nativeCompile/sn-filter-sim
```

Once started, it prints a message with its URL:

```
SolarNode Filter Simulator (0.1.1) started, visit
http://localhost:2008
```

Pass `--server.port=8081` (or set the `SERVER_PORT` environment variable) to use a different
port. The native executable listens only on the local machine (`127.0.0.1`); pass
`--server.address=0.0.0.0` to accept connections from other machines. It logs only warnings and
errors; pass `--logging.level.root=info` for the full log.

The native executable also opens its URL in your web browser when it starts (on Linux, only when
there is a graphical display). Pass `--sim.browser.open=false` (or set the `SIM_BROWSER_OPEN`
environment variable to `false`) to turn this off, or `--sim.browser.open=true` to turn it on when
running from source.

## External commands

The pvlib filters, POA Calculator and PV Expected Power Calculator, work as they do on a node. They
post their calculations to the pvlib server at their **Server URL**, which by default is
`http://127.0.0.1:8099`, where the SolarNodeOS `sn-pvlib` package runs it. When the Server URL is
blank, they run their **Command** instead: normally the `ghi-to-poa` or `pv-expected-power` script
of `sn-pvlib`.

To use the server, run it on the computer running the simulator. It is `sn-pvlib-server.py`, in
the `def` directory of the `net.solarnetwork.node.datum.filter.pvlib` bundle, with `sn_pvlib.py`
beside it, in a Python environment with pvlib installed. One server serves both filters:

```sh
python sn-pvlib-server.py
```

The [pvlib filter support](https://solarnetwork.github.io/solarnode-filter-sim/pvlib/) page of the
simulator's guide gives the steps to set up the server and start it on macOS, Linux, and Windows.

If the server is not running, or returns an error, the filter logs the error and leaves the datum
unchanged, like on a node. The Execution Flow shows each request and its result.

The simulator runs a command only when its full path is in the **Allowed Commands** list, on the
Environment tab of the inputs. Allow only programs you trust, as they run on the computer running
the simulator. A list of commands to allow in every simulation can also be set when starting the
simulator, with `--sim.commands.allowed=/path/to/command,/another/command`.

## Long runs

A run processes up to its **Maximum Datum** (on the Environment tab, 1,000 when blank), and its time
limit grows with it: 10 seconds per 1,000 datum. A result over 200 datum shows as a list you can
filter, and the Execution Flow's download menu saves the output or input datum as JSON, as one CSV,
or as a zip archive of one CSV per source ID. The simulator allows at most 100,000 datum and 10
minutes per run; change these when starting it with `--sim.max-datum` and `--sim.max-run-time` (such
as `30m`).

## Custom filters

The simulator can also run datum filters that you write yourself, from the SolarNode bundles you
build for them. Start the simulator with `--sim.filters.path` (or the `SIM_FILTERS_PATH`
environment variable) set to bundle jars, bundle project directories, or directories of them,
separated by commas:

```sh
java -jar sn-filter-sim-<version>.jar --sim.filters.path=~/dev/my-filters/build/
```

A bundle project directory is one with a `META-INF/MANIFEST.MF`, like the bundle projects of the
`solarnetwork-node` repository. The simulator loads its classes from the output folders its
Eclipse `build.properties` names, with its source folders for resources such as `.properties`
files. Without a `build.properties`, it uses the first of `build/eclipse`, `build/ant/classes`,
`bin`, `build/classes/java/main`, and `target/classes` that exists.

After you rebuild a filter, click **Reload** above the palette (or `POST /api/filter-types/reload`)
to load the custom filters again, without restarting the simulator. The next run uses the new
classes. The simulator loads copies of the jars, so a build can replace them while it runs.

The simulator reads each bundle's blueprint (`OSGI-INF/blueprint/*.xml`, or the
`Bundle-Blueprint` manifest header) and adds its user datum filters to the palette, the settings
forms, settings CSV import and export, and simulations. Its startup message lists the custom
filters, and any that are not available, with the reason. A filter is only available if every
service its blueprint gives it is one the simulator provides, such as the Datum Queue, task
scheduler, datum metadata, metadata services, instruction services, transient settings, and
metrics.

Custom filters need the JVM build, the `sn-filter-sim` jar of each release, which runs with
Java 25. The native executable cannot load classes, so it refuses `--sim.filters.path`.

> [!WARNING]
> A custom filter jar is code that runs with all the permissions of the simulator, so load only
> jars you trust. The JVM build listens on every network interface; pass
> `--server.address=127.0.0.1` to accept connections only from your own computer.

All the jars share one class loader, which can also use the classes of the SolarNode bundles the
simulator includes. Add any library jars your filters need to the path too, or embed them in
your bundle with its `Bundle-ClassPath` manifest header. The startup message warns about the
packages a bundle's `Import-Package` header names that no jar has, and about `net.solarnetwork`
packages it imports in a version range that does not include the simulator's version.

Custom filters appear under **Custom** in the palette. A saved simulation file names the bundle
and version of each custom filter it uses, so opening it in a simulator without that bundle, or
with another version, says which bundle it needs.

### Writing filters the simulator can run

The simulator creates each filter the way SolarNode does: with the blueprint's constructor
arguments and properties, then its settings, then its init method. It does not call an
`update-method` such as `configurationChanged`.

- **Time:** if the filter class also has a constructor that takes a `Clock` or `InstantSource`
  before the blueprint's arguments, the simulator uses it, with a clock that follows the datum
  timestamps. Give a filter that reads the time such a constructor, as the standard filters
  have, so it behaves the same in a simulation as on a node.
- **Services:** the blueprint can give the filter these services, as a `<reference>`, or with a
  `DynamicServiceTracker`:
  - `DatumQueue`, `DatumMetadataService`, `InstructionExecutionService` (which gives
    `SetControlParameter` instructions to the simulation's controls), and `ReactorService`
  - `TaskScheduler`, `TransientSettingDao`, and `MetricDao`
  - `MetadataService`: with the `(function=node)` filter, the Node Metadata Service, otherwise the
    metadata services of the simulation's environment
  - `TemporalTariffEvaluator` and `TariffScheduleProvider` (trackers only), and the filters, as a
    `<reference-list>` of `DatumFilterService`
  - the object mapper of an `ObjectMapperService` (`factory-method="getObjectMapper"`)
- **Common services:** the services that `BaseIdentifiable` and `BaseDatumFilterSupport` filters
  use (expressions, datum history, operational modes, placeholders, metadata, location, tariff
  schedules, and Local State) are always the simulator's, whatever the blueprint wires.
- **Not supported:** any other service, such as `IdentityService`, giving the filter the
  `bundleContext`, and a filter bean with a `factory-method`. A filter type that needs one of
  these is not available; datum pass through its filters unchanged, and imports keep their
  settings.
- **Settings:** the settings form comes from the filter's `getSettingSpecifiers()` and the
  message source of its `SettingSpecifierProviderFactory` service, as on a node.

## Custom datum sources

The bundles can also have [datum sources][datum-sources]: a managed service factory of a
`SimpleManagedJob` that polls the datum source with a `DatumDataSourcePollManagedJob`, as the
SolarNode datum source bundles have. They appear under **Custom** in the Datum Sources tab's **Add a
datum source** menu, and a settings CSV import adds their instances to that tab. The simulator wraps
each in its own poll and managed jobs, so its schedule, settings form, and polling work like the
standard datum sources'.

- **Time and randomness:** like a filter, a datum source class with a constructor that takes a
  `Clock` or `InstantSource` before the blueprint's arguments gets the simulated clock. A
  constructor that takes a `Clock` or `InstantSource`, then a `RandomGenerator`, is used first,
  with a random generator seeded for each datum source, so random datum repeat from run to run.
- **Services:** the filter services, plus `PlaceholderService`, `EventAdmin`,
  `LocationService`, `LocalStateDao`, `OperationalModesService`, `DatumService`,
  `ExpressionService`, and `TemporalRangesTariffEvaluator` (trackers only, which never find
  one). A datum source that needs any other service, such as a Modbus network or serial port,
  is not available.
- **Multi datum sources:** a `MultiDatumDataSource` (the poll job's `multiDatumDataSource`
  property) works too. Each poll offers every datum it returns, its settings keys start with
  `jobService.multiDatumDataSource.`, and Operational Mode Invokers match it like a node's.
  Without a `sourceId` property, it gets no "no Source ID" warning.
- **Published services:** the `DatumDataSource`, `MultiDatumDataSource`, `NodeControlProvider`,
  `InstructionHandler`, and `TariffScheduleProvider` interfaces of the managed job's
  `serviceProviderConfigurations` are what the simulation registers it as, so a
  `NodeControlProvider`'s controls work like the Mock Battery's.
- **Lifecycle:** the simulator does not call the datum source's `destroy-method`; the managed
  job's `serviceDidShutdown()` runs at the end of each run.

[datum-filters]: https://solarnetwork.github.io/solarnode-handbook/users/datum-filters/
[datum-sources]: https://solarnetwork.github.io/solarnode-handbook/users/datum-sources/
