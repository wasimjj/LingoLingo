@echo off
rem Starts ComfyUI for the MultiLingo asset pipeline.
rem   Program:   .tools\ComfyUI            (git-ignored)
rem   Python:    .tools\comfy_env\.venv    (git-ignored)
rem   Data:      .tools\comfy-data\{models,input,output,temp,user,custom_nodes}  (git-ignored)
rem   Workflows that belong to the project live in tools\comfy\workflows (tracked in git).
set ROOT=%~dp0
set DATA=%ROOT%.tools\comfy-data
if not exist "%DATA%\output" mkdir "%DATA%\output"
if not exist "%DATA%\logs" mkdir "%DATA%\logs"
cd /d "%ROOT%.tools\ComfyUI"
"%ROOT%.tools\comfy_env\.venv\Scripts\python.exe" main.py --base-directory "%DATA%" --listen 127.0.0.1 --port 8188 %*
