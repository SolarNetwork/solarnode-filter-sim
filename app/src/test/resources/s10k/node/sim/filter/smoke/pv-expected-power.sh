#!/bin/sh
# A stand-in for the sn-pvlib pv-expected-power command: outputs fixed powers,
# and the arguments it was given.
printf '{"p_ac":4321.5,"p_dc":4500.25,"pac0":5000,"clipping":false,"irradiance_source":"poa","poa_global":812.5,"args":"%s"}' "$*"
