# pvlib filter support

The **POA Irradiance Calculator (pvlib)** and **PV Expected Power Calculator (pvlib)** filters
calculate solar irradiance and expected PV power with [pvlib][pvlib], a Python library for modelling
solar PV systems. On a SolarNode, these filters send their calculations to a _pvlib server_ that
runs on the node. The simulator does the same thing, so to use these filters in a simulation, you
need to run the pvlib server on the computer where you run the simulator.

This page walks you through it:

1. [Set up the pvlib server](#set-up-the-pvlib-server). You only need to do this once.
2. [Start the pvlib server](#start-the-pvlib-server) whenever you want to use the pvlib filters,
   and leave it running while you use the simulator.

See the SolarNode Handbook's [POA Irradiance Calculator][poai] and
[PV Expected Generation][expgen] pages for what the filters do and how to configure them.

!!! note

	If the pvlib server is not running, the pvlib filters leave the datum unchanged, just like they
	would on a SolarNode, and the Execution Flow shows an error message that ends with
	`cannot connect`.

## Set up the pvlib server

Setting up the pvlib server takes these steps:

1. **Install Python 3.11,** the version of Python that SolarNode uses.
2. **Create a Python virtual environment named `solarnode`.** A virtual environment is a folder that
   holds its own copy of Python and of the libraries you install into it, so they do not affect
   anything else on your computer.
3. **Install pvlib into the virtual environment,** with Python's `pip` installer. This also
   installs the libraries that pvlib needs, such as pandas and NumPy, so it can take a few minutes.
4. **Download the pvlib server into the virtual environment's folder.** The server is two files,
   `sn-pvlib-server.py` and `sn_pvlib.py`, which must be in the same folder.

=== "macOS and Linux"

	These steps use [Homebrew][brew] to install Python. If you do not have Homebrew yet, install it
	first by following the instructions on its website.

	Open a terminal window, such as the **Terminal** app on macOS, and run these commands, one at a
	time:

	```sh
	# install Python 3.11
	brew install python@3.11

	# create the solarnode Python virtual environment
	python3.11 -m venv ~/.python/venv/solarnode

	# activate the solarnode Python virtual environment
	source ~/.python/venv/solarnode/bin/activate

	# install pvlib
	pip install pvlib

	# go to the solarnode virtual environment's folder
	cd ~/.python/venv/solarnode

	# download the pvlib server
	curl -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn-pvlib-server.py
	curl -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn_pvlib.py
	```

=== "Windows"

	These steps use the **winget** command, which comes with Windows 10 and 11, to install Python.
	If Windows says that `winget` is not recognized, install Python 3.11 with the Windows installer
	from [python.org][python-windows] instead.

	Open **PowerShell**, for example by searching for "PowerShell" in the Start menu, and install
	Python. If Windows asks whether to let the installer make changes to your device, choose
	**Yes**.

	```powershell
	# install Python 3.11
	winget install --exact --id Python.Python.3.11
	```

	Then close PowerShell, so that it finds the Python you just installed, open it again, and run
	these commands, one at a time:

	```powershell
	# create the solarnode Python virtual environment
	py -3.11 -m venv $HOME\.python\venv\solarnode

	# go to the solarnode virtual environment's folder
	cd $HOME\.python\venv\solarnode

	# install pvlib
	.\Scripts\python.exe -m pip install pvlib

	# download the pvlib server
	curl.exe -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn-pvlib-server.py
	curl.exe -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn_pvlib.py
	```

	On Windows, these steps run the virtual environment's own copy of Python, `Scripts\python.exe`,
	instead of _activating_ the virtual environment as the macOS and Linux steps do, because
	PowerShell does not allow the activation script to run unless you change its security
	settings.

## Start the pvlib server

Whenever you want to use the pvlib filters in a simulation, start the pvlib server:

1. **Open a terminal window,** or PowerShell on Windows.
2. **Start the pvlib server,** with the Python of the `solarnode` virtual environment. The
   `--idle-timeout 0` option keeps the server running until you stop it. Without it, the server
   stops by itself after 30 minutes without a request.
3. **Leave the window open** while you use the simulator. When the server starts, it prints a line
   that starts with `INFO listening on 127.0.0.1:8099`, and then it waits for the simulator's
   requests, without printing anything more.
4. **To stop the server,** press ++ctrl+c++ in its window, or close the window.

=== "macOS and Linux"

	```sh
	# activate the solarnode Python virtual environment
	source ~/.python/venv/solarnode/bin/activate

	# start the pvlib server
	python ~/.python/venv/solarnode/sn-pvlib-server.py --idle-timeout 0
	```

=== "Windows"

	```powershell
	# go to the solarnode virtual environment's folder
	cd $HOME\.python\venv\solarnode

	# start the pvlib server
	.\Scripts\python.exe sn-pvlib-server.py --idle-timeout 0
	```

To check that the server is running, open <http://127.0.0.1:8099/health> in your browser. It shows
the server's status, `"status": "ok"`, followed by the versions of Python and of the libraries it
uses.

The server only accepts requests from programs on the same computer, so the simulator and the
server must run on the same computer.

## Using the pvlib filters

Each pvlib filter's **Server URL** setting is `http://127.0.0.1:8099` by default, which is where the
pvlib server listens, so you do not need to change it. When you run a simulation, each step of a
pvlib filter shows a `server: ghi-to-poa` or `server: pv-expected-power` chip, and the step's
details show the request the filter sent to the server, and the server's result.

If you leave the **Server URL** empty, the filter runs its **Command** instead, like a SolarNode
does. That takes a different setup, which this page does not cover.

## Troubleshooting

`brew: command not found`
:   Homebrew is not installed. Install it by following the instructions on the [Homebrew][brew]
	website, then open a new terminal window and try again.

`py` is not recognized (Windows)
:   PowerShell does not know about the Python you installed yet. Close PowerShell, open it again,
	and try again.

`ModuleNotFoundError: No module named 'pvlib'`
:   The server was started with a Python that is not the `solarnode` virtual environment's. On
	macOS and Linux, run the `source` command to activate the virtual environment first. On
	Windows, start the server with `.\Scripts\python.exe` in the virtual environment's folder.

`ModuleNotFoundError: No module named 'sn_pvlib'`
:   The `sn_pvlib.py` file is missing from the virtual environment's folder. Run its download
	command again.

`ERROR cannot listen on 127.0.0.1:8099`
:   Another program is using the server's port, and the rest of the message says why, for example
	`Address already in use`. Often that other program is a pvlib server that is already running,
	perhaps in another window, which the simulator can use instead. Otherwise, start the server
	with another port, for example by adding `--port 8100` to the start command, and change each
	pvlib filter's **Server URL** to `http://127.0.0.1:8100` to match.

The Execution Flow shows an error that ends with `cannot connect`
:   The pvlib server is not running, or it is not listening at the filter's **Server URL**. Start
	the server, and run the simulation again.

## Updating

From time to time, you can update pvlib to its latest version, and download the latest pvlib
server. Stop the server first, if it is running, and then start it again afterwards.

=== "macOS and Linux"

	```sh
	# activate the solarnode Python virtual environment
	source ~/.python/venv/solarnode/bin/activate

	# update pvlib
	pip install --upgrade pvlib

	# go to the solarnode virtual environment's folder
	cd ~/.python/venv/solarnode

	# download the pvlib server again
	curl -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn-pvlib-server.py
	curl -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn_pvlib.py
	```

=== "Windows"

	```powershell
	# go to the solarnode virtual environment's folder
	cd $HOME\.python\venv\solarnode

	# update pvlib
	.\Scripts\python.exe -m pip install --upgrade pvlib

	# download the pvlib server again
	curl.exe -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn-pvlib-server.py
	curl.exe -LO https://raw.githubusercontent.com/SolarNetwork/solarnetwork-node/develop/net.solarnetwork.node.datum.filter.pvlib/def/sn_pvlib.py
	```

## Removing

To remove everything this page set up, stop the server, and delete the `solarnode` virtual
environment's folder. If nothing else on your computer uses Python 3.11, you can uninstall it too.

=== "macOS and Linux"

	```sh
	# delete the solarnode Python virtual environment
	rm -rf ~/.python/venv/solarnode

	# uninstall Python 3.11 (optional)
	brew uninstall python@3.11
	```

=== "Windows"

	```powershell
	# delete the solarnode Python virtual environment
	Remove-Item -Recurse -Force $HOME\.python\venv\solarnode

	# uninstall Python 3.11 (optional)
	winget uninstall --exact --id Python.Python.3.11
	```

[brew]: https://brew.sh/
[expgen]: https://solarnetwork.github.io/solarnode-handbook/users/datum-filters/pvlib-expgen/
[poai]: https://solarnetwork.github.io/solarnode-handbook/users/datum-filters/pvlib-poai/
[pvlib]: https://pvlib-python.readthedocs.io/
[python-windows]: https://www.python.org/downloads/windows/
