cmake_minimum_required(VERSION 3.22.1)

# Explicitly declare the project and its language to ensure C++ linkage
project(ancdsp LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(ancdsp SHARED ancdsp.cpp)

find_library(log-lib log)

target_link_libraries(ancdsp
    ${log-lib}
    # Ensure the C++ standard library is linked
    c++_shared
)
