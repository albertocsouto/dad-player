#!/usr/bin/env python3
"""Simulated Bluetooth headphones for the Android 17 emulator: an A2DP sink with AVRCP and absolute volume.

Requires: pip install bumble grpcio protobuf
Usage: headphones.py <address of the phone> <file to store the pairing keys>

The address is the output of: adb shell settings get secure bluetooth_address

Accepts one command per line on localhost:7700:
    connect | disconnect | play | pause | next | prev | vol <0-127> | status
"""

import argparse
import asyncio
import logging
from functools import reduce
from operator import or_

from bumble import avc, avrcp
from bumble.a2dp import A2DP_SBC_CODEC_TYPE, SbcMediaCodecInformation, make_audio_sink_service_sdp_records
from bumble.avdtp import AVDTP_AUDIO_MEDIA_TYPE, Listener, MediaCodecCapabilities, Protocol
from bumble.core import PhysicalTransport
from bumble.device import Device, DeviceConfiguration
from bumble.hci import Address
from bumble.pairing import PairingConfig
from bumble.transport import open_transport

NAME = "Test headphones"
ADDRESS = "F0:F1:F2:F3:F4:F5"
HEADPHONES_CLASS = 0x240404
CONTROL_PORT = 7700
CONNECT_TIMEOUT_S = 40
MAX_VOLUME = 127

A2DP_RECORD, AVRCP_CONTROLLER_RECORD, AVRCP_TARGET_RECORD = 0x10001, 0x10002, 0x10003

BUTTONS = {
    "play": avc.PassThroughFrame.OperationId.PLAY,
    "pause": avc.PassThroughFrame.OperationId.PAUSE,
    "next": avc.PassThroughFrame.OperationId.FORWARD,
    "prev": avc.PassThroughFrame.OperationId.BACKWARD,
}


def log(*values):
    print(*values, flush=True)


def every(flags):
    """All the values of a flag enum combined."""
    return reduce(or_, flags)


def codec_capabilities():
    codec = SbcMediaCodecInformation(
        sampling_frequency=SbcMediaCodecInformation.SamplingFrequency.SF_44100,
        channel_mode=every(SbcMediaCodecInformation.ChannelMode),
        block_length=every(SbcMediaCodecInformation.BlockLength),
        subbands=every(SbcMediaCodecInformation.Subbands),
        allocation_method=every(SbcMediaCodecInformation.AllocationMethod),
        minimum_bitpool_value=2,
        maximum_bitpool_value=53,
    )
    return MediaCodecCapabilities(AVDTP_AUDIO_MEDIA_TYPE, A2DP_SBC_CODEC_TYPE, codec)


class VolumeDelegate(avrcp.Delegate):
    """Keeps the volume the phone sets on the headphones."""

    def __init__(self):
        super().__init__([avrcp.EventId.VOLUME_CHANGED])
        self.volume = MAX_VOLUME // 2

    async def set_absolute_volume(self, volume):
        self.volume = volume
        log(f"volume set by the phone: {volume} ({volume * 100 // MAX_VOLUME}%)")


class Headphones:
    def __init__(self, phone_address, keys_file):
        self.phone_address = phone_address
        self.keys_file = keys_file
        self.connection = None
        self.stream_state = "idle"
        self.packets = 0
        self.volume = VolumeDelegate()

    async def run(self):
        async with await open_transport("android-netsim") as (source, sink):
            self.device = self.create_device(source, sink)
            await self.device.power_on()
            self.listener = Listener.for_device(self.device)
            self.listener.on("connection", self.add_audio_sink)
            self.remote_control = avrcp.Protocol(self.volume)
            self.remote_control.listen(self.device)
            await self.device.set_discoverable(True)
            await self.device.set_connectable(True)
            await asyncio.start_server(self.serve_commands, "127.0.0.1", CONTROL_PORT)
            log("ready:", self.device.public_address)
            await source.terminated

    def create_device(self, source, sink):
        config = DeviceConfiguration(
            name=NAME,
            address=Address(ADDRESS),
            class_of_device=HEADPHONES_CLASS,
            keystore=f"JsonKeyStore:{self.keys_file}",
            classic_enabled=True,
            le_enabled=False,
        )
        device = Device.from_config_with_hci(config, source, sink)
        device.sdp_service_records = {
            A2DP_RECORD: make_audio_sink_service_sdp_records(A2DP_RECORD),
            AVRCP_CONTROLLER_RECORD: avrcp.ControllerServiceSdpRecord(AVRCP_CONTROLLER_RECORD).to_service_attributes(),
            AVRCP_TARGET_RECORD: avrcp.TargetServiceSdpRecord(AVRCP_TARGET_RECORD).to_service_attributes(),
        }
        device.pairing_config_factory = lambda connection: PairingConfig(mitm=False)
        device.on("connection", self.on_connection)
        return device

    def on_connection(self, connection):
        if self.connection is connection:
            return
        self.connection = connection
        connection.on("disconnection", self.on_disconnection)
        log("link established")

    def on_disconnection(self, reason):
        self.connection = None
        self.stream_state = "idle"
        log("disconnected:", reason)

    def add_audio_sink(self, protocol):
        audio_sink = protocol.add_sink(codec_capabilities())
        audio_sink.on("start", lambda: self.set_stream_state("started"))
        audio_sink.on("suspend", lambda: self.set_stream_state("suspended"))
        audio_sink.on("stop", lambda: self.set_stream_state("stopped"))
        audio_sink.on("rtp_packet", self.count_packet)

    def set_stream_state(self, state):
        self.stream_state = state
        log("stream", state)

    def count_packet(self, packet):
        self.packets += 1

    async def connect(self):
        if self.connection is None:
            self.on_connection(await self.device.connect(self.phone_address, transport=PhysicalTransport.BR_EDR))
        connection = self.connection
        await connection.authenticate()
        await connection.encrypt()
        protocol = await Protocol.connect(connection)
        self.listener.set_server(connection, protocol)
        self.add_audio_sink(protocol)
        try:
            await self.remote_control.connect(connection)
        except Exception as error:
            log("remote control not connected:", repr(error))
        log("connected")

    async def press(self, button):
        await self.remote_control.send_key_event(button, True)
        await self.remote_control.send_key_event(button, False)

    async def execute(self, command, *arguments):
        if command == "connect":
            await asyncio.wait_for(self.connect(), CONNECT_TIMEOUT_S)
        elif command == "disconnect":
            await self.connection.disconnect()
        elif command in BUTTONS:
            await self.press(BUTTONS[command])
        elif command == "vol":
            self.volume.volume = int(arguments[0])
            self.remote_control.notify_volume_changed(self.volume.volume)
        elif command != "status":
            raise ValueError(f"unknown command: {command}")

    def status(self):
        is_connected = self.connection is not None
        return f"connected={is_connected} stream={self.stream_state} packets={self.packets} volume={self.volume.volume}"

    async def serve_commands(self, reader, writer):
        while words := (await reader.readline()).decode().split():
            try:
                await self.execute(*words)
                answer = f"ok {self.status()}"
            except Exception as error:
                answer = f"error {error!r}"
            writer.write(f"{answer}\n".encode())
            await writer.drain()
        writer.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("phone_address")
    parser.add_argument("keys_file")
    arguments = parser.parse_args()
    logging.basicConfig(level="WARNING")
    asyncio.run(Headphones(arguments.phone_address, arguments.keys_file).run())


if __name__ == "__main__":
    main()
