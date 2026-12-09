cmake_minimum_required(VERSION 3.22.1)
project(abcdabi C)

add_library(
    abcdabi
    SHARED
    abi_marker.c
)
