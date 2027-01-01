/*
    Copyright (c) 2026, Ministro contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package org.kde.ministro;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

public class QtElfInspector
{
    private static final int ELFCLASS32 = 1;
    private static final int ELFCLASS64 = 2;
    private static final int ELFDATA2LSB = 1;
    private static final int PT_LOAD = 1;

    public static class Info
    {
        public final String path;
        public final String name;
        public final String abi;
        public final int minApi;
        public final long minLoadAlign;
        public final long maxLoadAlign;
        public final String error;

        public Info(String path, String abi, int minApi,
                    long minLoadAlign, long maxLoadAlign, String error)
        {
            this.path = path;
            this.name = new File(path).getName();
            this.abi = abi == null ? "unknown" : abi;
            this.minApi = minApi;
            this.minLoadAlign = minLoadAlign;
            this.maxLoadAlign = maxLoadAlign;
            this.error = error;
        }

        public boolean hasError()
        {
            return error != null;
        }

        public boolean isAligned16K()
        {
            return !hasError()
                    && minLoadAlign >= 16384
                    && (minLoadAlign % 16384) == 0;
        }
    }

    private static int u8(byte[] b, int off)
    {
        return b[off] & 0xff;
    }

    private static int u16(byte[] b, int off)
    {
        return u8(b, off) | (u8(b, off + 1) << 8);
    }

    private static long u32(byte[] b, int off)
    {
        return ((long) u8(b, off))
                | ((long) u8(b, off + 1) << 8)
                | ((long) u8(b, off + 2) << 16)
                | ((long) u8(b, off + 3) << 24);
    }

    private static long u64(byte[] b, int off)
    {
        return u32(b, off) | (u32(b, off + 4) << 32);
    }

    private static String abiFromMachine(int machine)
    {
        switch (machine)
        {
            case 183: return "arm64-v8a";
            case 40: return "armeabi-v7a";
            case 62: return "x86_64";
            case 3: return "x86";
            default: return "unknown";
        }
    }

    private static byte[] readBytes(RandomAccessFile raf, long offset, int size)
            throws IOException
    {
        if (offset < 0 || size < 0 || offset + size > raf.length())
            throw new IOException("ELF read out of bounds");
        byte[] data = new byte[size];
        raf.seek(offset);
        raf.readFully(data);
        return data;
    }

    private static int findAndroidApi(RandomAccessFile raf, boolean is64,
                                      long shoff, int shentsize, int shnum,
                                      int shstrndx) throws IOException
    {
        if (shoff <= 0 || shentsize <= 0 || shnum <= 0 || shstrndx < 0
                || shstrndx >= shnum)
            return -1;

        byte[] shstr = null;
        long shstrOff = 0;
        int shstrSize = 0;
        for (int i = 0; i < shnum; ++i)
        {
            byte[] sh = readBytes(raf, shoff + (long) i * shentsize, shentsize);
            if (i != shstrndx)
                continue;
            if (is64)
            {
                shstrOff = u64(sh, 24);
                shstrSize = (int) Math.min(u64(sh, 32), 1024 * 1024);
            }
            else
            {
                shstrOff = u32(sh, 16);
                shstrSize = (int) Math.min(u32(sh, 20), 1024 * 1024);
            }
            shstr = readBytes(raf, shstrOff, shstrSize);
            break;
        }
        if (shstr == null)
            return -1;

        for (int i = 0; i < shnum; ++i)
        {
            byte[] sh = readBytes(raf, shoff + (long) i * shentsize, shentsize);
            int nameOff = (int) u32(sh, 0);
            if (nameOff < 0 || nameOff >= shstr.length)
                continue;
            int end = nameOff;
            while (end < shstr.length && shstr[end] != 0)
                ++end;
            String name = new String(shstr, nameOff, end - nameOff,
                    java.nio.charset.StandardCharsets.US_ASCII);
            if (!name.equals(".note.android.ident"))
                continue;

            long secOff;
            int secSize;
            if (is64)
            {
                secOff = u64(sh, 24);
                secSize = (int) Math.min(u64(sh, 32), 1024 * 1024);
            }
            else
            {
                secOff = u32(sh, 16);
                secSize = (int) Math.min(u32(sh, 20), 1024 * 1024);
            }
            if (secSize < 16)
                return -1;
            byte[] note = readBytes(raf, secOff, secSize);
            int namesz = (int) u32(note, 0);
            int descsz = (int) u32(note, 4);
            int nameEnd = 12 + namesz;
            int descOff = 12 + ((namesz + 3) & ~3);
            if (namesz < 0 || descsz < 4 || nameEnd > note.length
                    || descOff + 4 > note.length)
                return -1;
            String noteName = new String(note, 12, namesz - 1,
                    java.nio.charset.StandardCharsets.US_ASCII);
            if (!noteName.equals("Android"))
                return -1;
            long api = u32(note, descOff);
            if (api <= 0 || api > 1000)
                return -1;
            return (int) api;
        }
        return -1;
    }

    public static Info inspect(String path)
    {
        RandomAccessFile raf = null;
        try
        {
            raf = new RandomAccessFile(path, "r");
            byte[] ident = readBytes(raf, 0, 16);
            if (ident[0] != 0x7f || ident[1] != 'E'
                    || ident[2] != 'L' || ident[3] != 'F')
                throw new IOException("not an ELF file");
            int elfClass = u8(ident, 4);
            int elfData = u8(ident, 5);
            if (elfData != ELFDATA2LSB)
                throw new IOException("unsupported ELF endianness");
            boolean is64 = elfClass == ELFCLASS64;
            if (!is64 && elfClass != ELFCLASS32)
                throw new IOException("unsupported ELF class");

            byte[] eh = readBytes(raf, 0, is64 ? 64 : 52);
            int machine = u16(eh, 18);
            long phoff;
            long shoff;
            int phentsize;
            int phnum;
            int shentsize;
            int shnum;
            int shstrndx;
            if (is64)
            {
                phoff = u64(eh, 32);
                shoff = u64(eh, 40);
                phentsize = u16(eh, 54);
                phnum = u16(eh, 56);
                shentsize = u16(eh, 58);
                shnum = u16(eh, 60);
                shstrndx = u16(eh, 62);
            }
            else
            {
                phoff = u32(eh, 28);
                shoff = u32(eh, 32);
                phentsize = u16(eh, 42);
                phnum = u16(eh, 44);
                shentsize = u16(eh, 46);
                shnum = u16(eh, 48);
                shstrndx = u16(eh, 50);
            }

            if (phoff <= 0 || phentsize <= 0 || phnum <= 0 || phnum > 4096)
                throw new IOException("invalid ELF program headers");

            long minAlign = Long.MAX_VALUE;
            long maxAlign = 0;
            boolean foundLoad = false;
            for (int i = 0; i < phnum; ++i)
            {
                byte[] ph = readBytes(raf, phoff + (long) i * phentsize, phentsize);
                int type = (int) u32(ph, 0);
                if (type != PT_LOAD)
                    continue;
                long align = is64 ? u64(ph, 48) : u32(ph, 28);
                if (align > 0)
                {
                    foundLoad = true;
                    if (align < minAlign)
                        minAlign = align;
                    if (align > maxAlign)
                        maxAlign = align;
                }
            }
            if (!foundLoad)
                minAlign = 0;

            int minApi = findAndroidApi(raf, is64, shoff, shentsize, shnum, shstrndx);
            return new Info(path, abiFromMachine(machine), minApi,
                    minAlign == Long.MAX_VALUE ? 0 : minAlign, maxAlign, null);
        }
        catch (Exception e)
        {
            return new Info(path, "unknown", -1, 0, 0, e.toString());
        }
        finally
        {
            if (raf != null)
            {
                try
                {
                    raf.close();
                }
                catch (IOException ignored)
                {
                }
            }
        }
    }
}
