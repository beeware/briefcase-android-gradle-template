# libmain.so: the SDL_main() entry point that SDLActivity calls to run the app.
cmake_minimum_required(VERSION 3.22.1)
project(pygamemain C)

add_library(main SHARED main.c)
target_link_libraries(main log)
