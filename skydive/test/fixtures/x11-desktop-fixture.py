#!/usr/bin/env python3
import tkinter as tk

root = tk.Tk(className='NexusFixture')
root.title('NEXUS desktop fixture - Ready')
root.geometry('640x360+80+80')
state = {'clicks': 0, 'keys': 0}

def clicked():
    state['clicks'] += 1
    button.config(text=f'Clicked {state["clicks"]}')
    root.title(f'NEXUS desktop fixture - Clicked {state["clicks"]}')

button = tk.Button(root, text='Activate fixture - Ready', command=clicked, font=('Sans', 18))
button.pack(fill='both', expand=True)

def on_key(_event):
    state['keys'] += 1
    button.config(text=f'Key {state["keys"]}')
    root.title(f'NEXUS desktop fixture - Key {state["keys"]}')

root.bind('<Return>', on_key)
root.bind('<MouseWheel>', lambda _event: button.config(text='Scrolled'))
root.after(300, root.focus_force)
print('READY', flush=True)
root.mainloop()
